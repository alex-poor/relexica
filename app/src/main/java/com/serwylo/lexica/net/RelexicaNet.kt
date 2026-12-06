package com.serwylo.lexica.net

import android.util.Log

/**
 * Bridge to the native p2p networking library (`relexica-net`, M7).
 *
 * The native library is built for ARM only (p2panda/iroh is cross-compiled for
 * `arm64-v8a`/`armeabi-v7a`), so on an x86 device/emulator the library fails to
 * load and [isAvailable] is false — the app still runs, just without live p2p
 * multiplayer. Callers must check [isAvailable] before using native features.
 */
object RelexicaNet {

    private const val TAG = "RelexicaNet"

    private val loaded: Boolean = try {
        System.loadLibrary("relexica_net")
        true
    } catch (t: Throwable) {
        Log.i(TAG, "Native p2p library unavailable on this device: ${t.message}")
        false
    }

    fun isAvailable(): Boolean = loaded

    /** Native version string — used to confirm the library loaded. */
    external fun nativeVersion(): String

    fun version(): String? =
        if (loaded) {
            try {
                nativeVersion()
            } catch (t: Throwable) {
                Log.w(TAG, "nativeVersion() failed", t)
                null
            }
        } else {
            null
        }
}
