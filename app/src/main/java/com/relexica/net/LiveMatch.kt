package com.relexica.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Match-level client over [RelexicaNet]'s dumb pipe (M7, step 1: identity +
 * presence). Joins a match, heartbeats this player's presence, and tracks the
 * other players from their heartbeats. Later steps add start/score/result.
 *
 * All broadcasts are snapshots, not deltas, so a peer that misses messages heals
 * on the next one. The protocol is one JSON object per message, tagged by `t`.
 */
class LiveMatch(private val scope: CoroutineScope) {

    enum class Status { IDLE, CONNECTING, CONNECTED, FAILED }

    data class Peer(
        val id: String,
        val name: String,
        val cc: String,
        val score: Int,
        val lastSeen: Long,
    )

    var myId: String? = null
        private set
    var myName: String = ""
        private set
    var myCc: String = ""
        private set

    private val _status = MutableStateFlow(Status.IDLE)
    val status: StateFlow<Status> = _status

    private val _peers = MutableStateFlow<List<Peer>>(emptyList())
    val peers: StateFlow<List<Peer>> = _peers

    private val peerMap = linkedMapOf<String, Peer>()
    private var loop: Job? = null

    /** Join the match [code] and start heartbeating as [name] (region [cc]). Non-blocking. */
    fun join(code: String, name: String, cc: String) {
        if (loop != null) return
        myName = name
        myCc = cc
        _status.value = Status.CONNECTING
        loop = scope.launch(Dispatchers.IO) {
            val id = RelexicaNet.joinMatch(code)
            if (id == null || id.startsWith("error")) {
                _status.value = Status.FAILED
                return@launch
            }
            myId = id.take(ID_LEN)
            _status.value = Status.CONNECTED

            var lastHello = 0L
            while (isActive) {
                val now = System.currentTimeMillis()
                if (now - lastHello >= HELLO_INTERVAL_MS) {
                    sendHello()
                    lastHello = now
                }
                RelexicaNet.poll().forEach { handle(it, now) }
                prune(now)
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    /** Leave the match and tear the node down. */
    fun leave() {
        loop?.cancel()
        loop = null
        peerMap.clear()
        _peers.value = emptyList()
        _status.value = Status.IDLE
        myId = null
        RelexicaNet.leave()
    }

    private fun sendHello() {
        val me = myId ?: return
        val o = JSONObject().put("t", "hello").put("id", me).put("name", myName).put("cc", myCc)
        RelexicaNet.send(o.toString())
    }

    private fun handle(msg: String, now: Long) {
        val o = try {
            JSONObject(msg)
        } catch (e: Exception) {
            return
        }
        when (o.optString("t")) {
            "hello" -> {
                val id = o.optString("id")
                if (id.isEmpty() || id == myId) return
                val prev = peerMap[id]
                peerMap[id] = Peer(
                    id = id,
                    name = o.optString("name", "?"),
                    cc = o.optString("cc", ""),
                    score = prev?.score ?: 0,
                    lastSeen = now,
                )
                publish()
            }
            // start / score / result land in later steps.
        }
    }

    private fun prune(now: Long) {
        val removed = peerMap.entries.removeAll { now - it.value.lastSeen > PEER_TIMEOUT_MS }
        if (removed) publish()
    }

    private fun publish() {
        _peers.value = peerMap.values.sortedBy { it.name.lowercase() }
    }

    companion object {
        const val ID_LEN = 8
        // Heartbeat often; tolerate long gaps before dropping a peer. Gossip
        // delivery to the host can be intermittent until the mesh converges
        // (see docs/MULTIPLAYER_DESIGN.md), so a short timeout makes peers flicker.
        private const val HELLO_INTERVAL_MS = 1_000L
        private const val POLL_INTERVAL_MS = 500L
        private const val PEER_TIMEOUT_MS = 30_000L
    }
}
