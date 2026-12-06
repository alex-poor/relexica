//! Relexica peer-to-peer match transport (M7).
//!
//! A match is a gossip topic derived from a short match code: every player
//! publishes their events (found words, score) to the topic and receives the
//! others'. Built on p2panda-net's gossip over iroh.
//!
//! This step brings the stack up and proves it initialises on-device; the live
//! match loop (holding the node, forwarding received events to Kotlin) lands in
//! the next increment.

use jni::objects::{JClass, JObject, JString};
use jni::sys::jstring;
use jni::JNIEnv;

use p2panda_core::Hash;
use p2panda_net::iroh_mdns::MdnsDiscoveryMode;
use p2panda_net::{AddressBook, Discovery, Endpoint, Gossip, MdnsDiscovery};

/// Smoke-test entry point: returns the native library version so the Kotlin side
/// can confirm the .so built, packaged and loaded.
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
/// Android for a ConnectivityManager to watch for network changes — inside a
/// tokio task, so it dies silently and network-change detection never runs. The
/// Context is kept as a global ref for the life of the process on purpose:
/// `ndk_context` keeps the raw pointer, so letting the local ref lapse would
/// leave it dangling. Safe to call more than once.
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
    // The pointer above outlives this scope, so the reference has to as well.
    std::mem::forget(global);
}

/// Bring up the p2panda-net stack, join the match topic derived from `code`,
/// publish one hello, and return this node's id as a string (or `error: ...`).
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
    let text = match run_start_match(&code) {
        Ok(id) => id,
        Err(e) => format!("error: {e}"),
    };
    env.new_string(text)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn run_start_match(code: &str) -> anyhow::Result<String> {
    let runtime = tokio::runtime::Runtime::new()?;
    runtime.block_on(async move {
        let topic = Hash::digest(format!("relexica-match-{code}").as_bytes()).into();

        let book = AddressBook::builder().spawn().await?;
        let ep = Endpoint::builder(book.clone()).spawn().await?;
        let _mdns = MdnsDiscovery::builder(book.clone(), ep.clone())
            .mode(MdnsDiscoveryMode::Active)
            .spawn()
            .await?;
        let _disc = Discovery::builder(book.clone(), ep.clone()).spawn().await?;
        let gossip = Gossip::builder(book.clone(), ep.clone()).spawn().await?;

        let iroh = ep.endpoint().await?;
        let id = iroh.id().to_string();

        let pool = gossip.stream(topic).await?;
        let _ = pool.publish(format!("relexica hello {id}").as_bytes()).await;

        Ok::<String, anyhow::Error>(id)
    })
}
