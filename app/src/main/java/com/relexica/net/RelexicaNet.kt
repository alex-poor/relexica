package com.relexica.net

import android.content.Context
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

    /** Native: hand Android's Context to the iroh stack. Call once before matches. */
    private external fun initAndroid(context: Context)

    private var androidInited = false

    /**
     * Initialise the native network stack with the app Context. Must run before
     * [joinMatch] so iroh can watch for network changes. Safe to call repeatedly.
     */
    @Synchronized
    fun init(context: Context) {
        if (!loaded || androidInited) return
        try {
            initAndroid(context.applicationContext)
            androidInited = true
        } catch (t: Throwable) {
            Log.w(TAG, "initAndroid() failed", t)
        }
    }

    /** Native: bring up the transport, join the match [code]'s topic, return node id. */
    private external fun startMatch(code: String): String

    /**
     * Join the match identified by [code], returning this node's id (or null if
     * the native library is unavailable or the stack failed to start).
     */
    fun joinMatch(code: String): String? =
        if (loaded) {
            try {
                startMatch(code)
            } catch (t: Throwable) {
                Log.w(TAG, "startMatch() failed", t)
                null
            }
        } else {
            null
        }

    private external fun publishEvent(event: String)

    private external fun pollEvents(): String

    private external fun connectTo(peer: String)

    private external fun stopMatch()

    /** Dial a host directly by its node id (from an invite ticket). */
    fun connect(hostId: String) {
        if (!loaded) return
        try {
            connectTo(hostId)
        } catch (t: Throwable) {
            Log.w(TAG, "connectTo() failed", t)
        }
    }

    /** Broadcast one event to the match's peers (no-op if no match is running). */
    fun send(event: String) {
        if (!loaded) return
        try {
            publishEvent(event)
        } catch (t: Throwable) {
            Log.w(TAG, "publishEvent() failed", t)
        }
    }

    /** Drain events received from peers since the last call. */
    fun poll(): List<String> {
        if (!loaded) return emptyList()
        return try {
            pollEvents().split('\n').filter { it.isNotEmpty() }
        } catch (t: Throwable) {
            Log.w(TAG, "pollEvents() failed", t)
            emptyList()
        }
    }

    /** Leave the current match and tear the node down. */
    fun leave() {
        if (!loaded) return
        try {
            stopMatch()
        } catch (t: Throwable) {
            Log.w(TAG, "stopMatch() failed", t)
        }
    }
}
