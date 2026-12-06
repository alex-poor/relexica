//! Relexica peer-to-peer match transport (M7).
//!
//! A match is a short code. Peers find each other with p2panda-net gossip on the
//! topic derived from the code, but gossip is used ONLY as a rendezvous: each
//! peer broadcasts its endpoint id there, and the moment a peer learns another's
//! id it opens a **direct iroh connection** and runs the match over that. Gossip
//! membership is flaky for a tiny group (it converges then drops); a direct QUIC
//! connection is stable, so all match traffic goes over it. This mirrors how
//! diaswarm carries its payload over a direct ALPN protocol rather than gossip.
//!
//! The game uses:
//!   * [`start_match`]  — join, rendezvous, and keep connections alive;
//!   * [`publish_event`]— send one event (found word, score) to all peers;
//!   * [`poll_events`]  — drain events received since the last poll;
//!   * [`stop_match`]   — tear everything down.
//!
//! Events are opaque UTF-8 strings here; the game protocol lives in Kotlin. A
//! polled inbox (not JNI callbacks) feeds the game's frame loop without
//! attaching native threads.

use std::collections::{HashSet, VecDeque};
use std::sync::{Arc, Mutex, OnceLock};

use jni::objects::{JClass, JObject, JString};
use jni::sys::jstring;
use jni::JNIEnv;

use futures_util::StreamExt;
use iroh::endpoint::Connection;
use iroh::protocol::{AcceptError, ProtocolHandler};
use p2panda_core::{Hash, SigningKey, VerifyingKey};
use p2panda_net::iroh_mdns::MdnsDiscoveryMode;
use p2panda_net::{AddressBook, Discovery, Endpoint, Gossip, MdnsDiscovery};
use tokio::sync::broadcast;

const ALPN: &[u8] = b"relexica/match/0";
const MAX_MSG: usize = 1 << 20;

/// A live match. The runtime drives rendezvous and all peer connections; the
/// broadcast channel fans one outbound event out to every peer, and the inbox
/// collects what arrives. Dropping it shuts the node and connections down.
struct MatchSession {
    _runtime: tokio::runtime::Runtime,
    outbound: broadcast::Sender<Vec<u8>>,
    inbox: Arc<Mutex<VecDeque<Vec<u8>>>>,
}

fn session_slot() -> &'static Mutex<Option<MatchSession>> {
    static SLOT: OnceLock<Mutex<Option<MatchSession>>> = OnceLock::new();
    SLOT.get_or_init(|| Mutex::new(None))
}

/// Accepts inbound match connections and runs them like dialled ones.
#[derive(Clone, Debug)]
struct MatchProto {
    outbound: broadcast::Sender<Vec<u8>>,
    inbox: Arc<Mutex<VecDeque<Vec<u8>>>>,
}

impl ProtocolHandler for MatchProto {
    async fn accept(&self, connection: Connection) -> Result<(), AcceptError> {
        let (send, recv) = connection.accept_bi().await.map_err(AcceptError::from_err)?;
        let inbox = self.inbox.clone();
        tokio::spawn(read_loop(recv, inbox));
        // Run the writer here so the connection stays open for the match.
        write_loop(send, self.outbound.subscribe()).await;
        Ok(())
    }
}

/// Smoke-test entry point: returns the native library version.
#[no_mangle]
pub extern "system" fn Java_com_relexica_net_RelexicaNet_nativeVersion<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jstring {
    let version = format!("relexica-net {}", env!("CARGO_PKG_VERSION"));
    env.new_string(version).expect("new_string").into_raw()
}

/// Give the network stack Android's `Context`, once, before any match starts.
/// Without it iroh panics ("android context was not initialized") reaching for a
/// ConnectivityManager. The Context is kept as a global ref for the process.
#[no_mangle]
pub extern "system" fn Java_com_relexica_net_RelexicaNet_initAndroid<'a>(
    env: JNIEnv<'a>,
    _class: JClass<'a>,
    context: JObject<'a>,
) {
    static DONE: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);
    if DONE.swap(true, std::sync::atomic::Ordering::SeqCst) {
        return;
    }
    let Ok(vm) = env.get_java_vm() else { return };
    let Ok(global) = env.new_global_ref(context) else { return };
    unsafe {
        ndk_context::initialize_android_context(
            vm.get_java_vm_pointer() as *mut std::ffi::c_void,
            global.as_raw() as *mut std::ffi::c_void,
        );
    }
    std::mem::forget(global);
}

/// Join the match for `code`, rendezvous, and keep connections live. Returns
/// this node's id (or `error: ...`). Replaces any existing session.
#[no_mangle]
pub extern "system" fn Java_com_relexica_net_RelexicaNet_startMatch<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    code: JString<'a>,
) -> jstring {
    let code: String = match env.get_string(&code) {
        Ok(s) => s.into(),
        Err(_) => return std::ptr::null_mut(),
    };
    let text = match start_match(&code) {
        Ok(id) => id,
        Err(e) => format!("error: {e}"),
    };
    env.new_string(text)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

/// Send one event (opaque UTF-8) to every connected peer.
#[no_mangle]
pub extern "system" fn Java_com_relexica_net_RelexicaNet_publishEvent<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    event: JString<'a>,
) {
    let Ok(event) = env.get_string(&event) else { return };
    let event: String = event.into();
    if let Ok(slot) = session_slot().lock() {
        if let Some(session) = slot.as_ref() {
            // Err just means no peers are connected yet; events are snapshots.
            let _ = session.outbound.send(event.into_bytes());
        }
    }
}

/// Drain events received from peers since the last call, newline-separated.
#[no_mangle]
pub extern "system" fn Java_com_relexica_net_RelexicaNet_pollEvents<'a>(
    env: JNIEnv<'a>,
    _class: JClass<'a>,
) -> jstring {
    let mut out = String::new();
    if let Ok(slot) = session_slot().lock() {
        if let Some(session) = slot.as_ref() {
            if let Ok(mut q) = session.inbox.lock() {
                let joined: Vec<String> = q
                    .drain(..)
                    .map(|b| String::from_utf8_lossy(&b).into_owned())
                    .collect();
                out = joined.join("\n");
            }
        }
    }
    env.new_string(out)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

/// Tear down the current match, if any.
#[no_mangle]
pub extern "system" fn Java_com_relexica_net_RelexicaNet_stopMatch(
    _env: JNIEnv,
    _class: JClass,
) {
    stop_match();
}

fn stop_match() {
    if let Ok(mut slot) = session_slot().lock() {
        let _ = slot.take();
    }
}

fn start_match(code: &str) -> anyhow::Result<String> {
    stop_match();

    let runtime = tokio::runtime::Builder::new_multi_thread()
        .enable_all()
        .build()?;

    let inbox: Arc<Mutex<VecDeque<Vec<u8>>>> = Arc::new(Mutex::new(VecDeque::new()));
    let (out_tx, _) = broadcast::channel::<Vec<u8>>(256);
    let code = code.to_string();

    let inbox_setup = inbox.clone();
    let out_setup = out_tx.clone();

    let node_id = runtime.block_on(async move {
        let topic = Hash::digest(format!("relexica-match-{code}").as_bytes()).into();

        let signing_key = SigningKey::generate();
        let my_id = signing_key.verifying_key().to_hex();

        let book = AddressBook::builder().spawn().await?;
        let ep = Endpoint::builder(book.clone())
            .signing_key(signing_key)
            .spawn()
            .await?;
        let mdns = MdnsDiscovery::builder(book.clone(), ep.clone())
            .mode(MdnsDiscoveryMode::Active)
            .spawn()
            .await?;
        let disc = Discovery::builder(book.clone(), ep.clone()).spawn().await?;
        let gossip = Gossip::builder(book.clone(), ep.clone()).spawn().await?;

        // Accept inbound match connections.
        ep.accept(
            ALPN,
            MatchProto { outbound: out_setup.clone(), inbox: inbox_setup.clone() },
        )
        .await?;

        // Rendezvous over gossip: announce our id, dial peers we learn about.
        let pool = gossip.stream(topic).await?;
        let mut rx = pool.subscribe();

        let connected: Arc<Mutex<HashSet<String>>> = Arc::new(Mutex::new(HashSet::new()));
        let my_id_task = my_id.clone();

        tokio::spawn(async move {
            // Keep the whole stack alive for the life of the match.
            let _book = book;
            let _mdns = mdns;
            let _disc = disc;
            let _gossip = gossip;

            // Announce our id on the topic every second.
            let pool_announce = pool.clone();
            let announce_id = my_id_task.clone();
            tokio::spawn(async move {
                loop {
                    let _ = pool_announce.publish(announce_id.clone().into_bytes()).await;
                    tokio::time::sleep(std::time::Duration::from_secs(1)).await;
                }
            });

            // Learn peer ids; the lexicographically-smaller id dials, the other
            // accepts, so each pair forms exactly one connection.
            while let Some(Ok(bytes)) = rx.next().await {
                let peer = String::from_utf8_lossy(&bytes).into_owned();
                if peer.is_empty() || peer == my_id_task {
                    continue;
                }
                if my_id_task >= peer {
                    continue; // the other side dials us
                }
                {
                    let mut set = connected.lock().unwrap();
                    if !set.insert(peer.clone()) {
                        continue; // already dialling/connected
                    }
                }
                let ep_dial = ep.clone();
                let inbox_dial = inbox_setup.clone();
                let out_dial = out_setup.clone();
                let connected_dial = connected.clone();
                tokio::spawn(async move {
                    if let Err(_e) = dial_peer(&ep_dial, &peer, inbox_dial, out_dial).await {
                        // Allow a later retry if the dial failed.
                        connected_dial.lock().unwrap().remove(&peer);
                    }
                });
            }
        });

        Ok::<String, anyhow::Error>(my_id)
    })?;

    let session = MatchSession { _runtime: runtime, outbound: out_tx, inbox };
    if let Ok(mut slot) = session_slot().lock() {
        *slot = Some(session);
    }
    Ok(node_id)
}

async fn dial_peer(
    ep: &Endpoint,
    peer_id: &str,
    inbox: Arc<Mutex<VecDeque<Vec<u8>>>>,
    outbound: broadcast::Sender<Vec<u8>>,
) -> anyhow::Result<()> {
    let id: VerifyingKey = peer_id.parse()?;
    let conn = ep.connect(id, ALPN).await?;
    let (send, recv) = conn.open_bi().await?;
    tokio::spawn(read_loop(recv, inbox));
    write_loop(send, outbound.subscribe()).await;
    Ok(())
}

/// Read length-prefixed frames off a stream into the inbox until it closes.
async fn read_loop(mut recv: iroh::endpoint::RecvStream, inbox: Arc<Mutex<VecDeque<Vec<u8>>>>) {
    loop {
        let mut len = [0u8; 4];
        if recv.read_exact(&mut len).await.is_err() {
            break;
        }
        let n = u32::from_be_bytes(len) as usize;
        if n == 0 || n > MAX_MSG {
            break;
        }
        let mut buf = vec![0u8; n];
        if recv.read_exact(&mut buf).await.is_err() {
            break;
        }
        if let Ok(mut q) = inbox.lock() {
            q.push_back(buf);
        }
    }
}

/// Write each broadcast event as a length-prefixed frame until the stream or
/// channel closes.
async fn write_loop(mut send: iroh::endpoint::SendStream, mut rx: broadcast::Receiver<Vec<u8>>) {
    loop {
        match rx.recv().await {
            Ok(msg) => {
                let len = (msg.len() as u32).to_be_bytes();
                if send.write_all(&len).await.is_err() {
                    break;
                }
                if send.write_all(&msg).await.is_err() {
                    break;
                }
            }
            Err(broadcast::error::RecvError::Lagged(_)) => continue,
            Err(broadcast::error::RecvError::Closed) => break,
        }
    }
}
