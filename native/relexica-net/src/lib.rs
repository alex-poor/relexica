//! Relexica peer-to-peer networking (M7). JNI entry points; the p2panda/iroh
//! transport is layered on top in later work.

use jni::objects::JClass;
use jni::sys::jstring;
use jni::JNIEnv;

/// Smoke-test entry point: returns the native library version so the Kotlin side
/// can confirm the .so built, packaged and loaded.
#[no_mangle]
pub extern "system" fn Java_com_serwylo_lexica_net_RelexicaNet_nativeVersion<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jstring {
    let version = format!("relexica-net {}", env!("CARGO_PKG_VERSION"));
    env.new_string(version)
        .expect("new_string")
        .into_raw()
}
