//! Relexica peer-to-peer match transport (M7).
//!
//! A match is a gossip topic derived from a short match code. [`start_match`]
//! brings up a p2panda-net node, joins the topic, and keeps it alive on a tokio
//! runtime held in a global session. The game then:
//!
//!   * [`publish_event`] — broadcast one event (a found word, a score) to peers;
//!   * [`poll_events`]   — drain events received from peers since the last poll;
//!   * [`stop_match`]    — tear the node down.
//!
//! Events are opaque UTF-8 strings on this side: the game protocol (who scored
//! what) lives in Kotlin. Receiving uses a polled inbox rather than JNI
//! callbacks — a game already has a frame/timer loop to drain it from, and it
//! avoids caching a JavaVM and attaching native threads.

use std::collections::VecDeque;
use std::sync::{Arc, Mutex, OnceLock};

use jni::objects::{JClass, JObject, JString};
use jni::sys::jstring;
use jni::JNIEnv;

use futures_util::StreamExt;
use p2panda_core::Hash;
use p2panda_net::iroh_mdns::MdnsDiscoveryMode;
use p2panda_net::{AddressBook, Discovery, Endpoint, Gossip, MdnsDiscovery};
use tokio::sync::mpsc;

/// A live match: the runtime drives the node and the bridge task; the channels
/// move events in and out. Dropping it (see [`stop_match`]) shuts the node down.
struct MatchSession {
    _runtime: tokio::runtime::Runtime,
    outbound: mpsc::UnboundedSender<Vec<u8>>,
    inbox: Arc<Mutex<VecDeque<Vec<u8>>>>,
}

fn session_slot() -> &'static Mutex<Option<MatchSession>> {
    static SLOT: OnceLock<Mutex<Option<MatchSession>>> = OnceLock::new();
    SLOT.get_or_init(|| Mutex::new(None))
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
///
/// Without it iroh panics ("android context was not initialized") when it asks
/// Android for a ConnectivityManager — inside a tokio task, so it dies silently.
/// The Context is kept as a global ref for the life of the process on purpose.
/// Safe to call more than once.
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

/// Join the match topic for `code`, keep the node live, and return this node's
/// id (or `error: ...`). Replaces any existing session.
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

/// Broadcast one event (an opaque UTF-8 string) to the match's peers.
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
            let _ = session.outbound.send(event.into_bytes());
        }
    }
}

/// Drain events received from peers since the last call, newline-separated
/// (empty string if none or no match is running).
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
        // Dropping the session drops its runtime, which shuts the node down.
        let _ = slot.take();
    }
}

fn start_match(code: &str) -> anyhow::Result<String> {
    stop_match();

    let runtime = tokio::runtime::Builder::new_multi_thread()
        .enable_all()
        .build()?;

    let inbox: Arc<Mutex<VecDeque<Vec<u8>>>> = Arc::new(Mutex::new(VecDeque::new()));
    let (out_tx, mut out_rx) = mpsc::unbounded_channel::<Vec<u8>>();

    let inbox_bridge = inbox.clone();
    let code = code.to_string();

    let node_id = runtime.block_on(async move {
        let topic = Hash::digest(format!("relexica-match-{code}").as_bytes()).into();

        let book = AddressBook::builder().spawn().await?;
        let ep = Endpoint::builder(book.clone()).spawn().await?;
        let mdns = MdnsDiscovery::builder(book.clone(), ep.clone())
            .mode(MdnsDiscoveryMode::Active)
            .spawn()
            .await?;
        let disc = Discovery::builder(book.clone(), ep.clone()).spawn().await?;
        let gossip = Gossip::builder(book.clone(), ep.clone()).spawn().await?;

        let iroh = ep.endpoint().await?;
        let node_id = iroh.id().to_string();

        let pool = gossip.stream(topic).await?;
        let mut rx = pool.subscribe();

        // One task owns every network handle for the life of the match and
        // bridges both directions: inbound gossip -> inbox, outbound -> gossip.
        // It ends when the outbound channel closes or the runtime is dropped.
        tokio::spawn(async move {
            let _book = book;
            let _ep = ep;
            let _mdns = mdns;
            let _disc = disc;
            let _gossip = gossip;
            loop {
                tokio::select! {
                    inbound = rx.next() => {
                        if let Some(Ok(bytes)) = inbound {
                            if let Ok(mut q) = inbox_bridge.lock() {
                                q.push_back(bytes.to_vec());
                            }
                        }
                    }
                    outbound = out_rx.recv() => {
                        match outbound {
                            Some(msg) => { let _ = pool.publish(msg).await; }
                            None => break,
                        }
                    }
                }
            }
        });

        Ok::<String, anyhow::Error>(node_id)
    })?;

    let session = MatchSession {
        _runtime: runtime,
        outbound: out_tx,
        inbox,
    };
    if let Ok(mut slot) = session_slot().lock() {
        *slot = Some(session);
    }
    Ok(node_id)
}
