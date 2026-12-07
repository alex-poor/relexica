package com.relexica.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * The single, process-level owner of a live match over [RelexicaNet]'s dumb pipe
 * (M7). The native match session is a global, so exactly one poll loop may drain
 * it — this object. The lobby and the in-game screen both observe it.
 *
 * Protocol: one JSON object per gossip/connection message, tagged by `t`. Every
 * recurring message is a snapshot, not a delta, so a peer heals on the next one.
 *
 *   hello  {id,name,cc}              presence heartbeat
 *   start  {at, data}               host starts: `data` is a SharedGameData URI
 *   score  {id,name,s}              running score snapshot
 */
object MatchManager {

    enum class Status { IDLE, CONNECTING, CONNECTED, FAILED }

    data class Peer(val id: String, val name: String, val cc: String, val lastSeen: Long)

    data class ScoreEntry(val id: String, val name: String, val score: Int)

    /** A match start: the shared board as a SharedGameData URI, and when to begin. */
    data class StartInfo(val dataUri: String, val startAt: Long)

    /** A noteworthy long word found during the match (≥6 letters), or a record.
     *  The banner shows only the length, never the word — it's a blind race. */
    data class Announcement(
        val name: String,
        val len: Int,
        val record: Boolean,
        val mine: Boolean,
        val ts: Long,
    )

    /** The match's longest word and who found it — revealed at the end for kudos. */
    data class RecordInfo(val name: String, val word: String, val len: Int)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var myId: String? = null
        private set
    /** Full node id (verifying key) — the ticket shared in an online invite. */
    var myFullId: String? = null
        private set
    var myName: String = ""
        private set
    var myCc: String = ""
        private set

    private var pendingConnectHost: String? = null

    private val _status = MutableStateFlow(Status.IDLE)
    val status: StateFlow<Status> = _status

    private val _peers = MutableStateFlow<List<Peer>>(emptyList())
    val peers: StateFlow<List<Peer>> = _peers

    private val _scores = MutableStateFlow<List<ScoreEntry>>(emptyList())
    val scores: StateFlow<List<ScoreEntry>> = _scores

    /** Set when a match start is broadcast or received; the lobby launches on it. */
    private val _start = MutableStateFlow<StartInfo?>(null)
    val start: StateFlow<StartInfo?> = _start

    /** Final scores reported at the end of a match, highest first. */
    private val _results = MutableStateFlow<List<ScoreEntry>>(emptyList())
    val results: StateFlow<List<ScoreEntry>> = _results

    /** The latest long-word/record announcement to flash in the HUD. */
    private val _announcement = MutableStateFlow<Announcement?>(null)
    val announcement: StateFlow<Announcement?> = _announcement

    /** The match's longest word so far (for the end-of-match kudos). */
    private val _record = MutableStateFlow<RecordInfo?>(null)
    val record: StateFlow<RecordInfo?> = _record

    /** Longest word (letters) seen this match — the record to beat. */
    private var recordLen = 0

    private val peerMap = linkedMapOf<String, Peer>()
    private val scoreMap = linkedMapOf<String, ScoreEntry>()
    private val resultMap = linkedMapOf<String, ScoreEntry>()
    private var loop: Job? = null

    /** Join the match [code] as [name] (region [cc]). Non-blocking; idempotent. */
    fun join(code: String, name: String, cc: String) {
        if (loop != null) return
        myName = name
        myCc = cc
        _status.value = Status.CONNECTING
        loop = scope.launch {
            val id = RelexicaNet.joinMatch(code)
            if (id == null || id.startsWith("error")) {
                _status.value = Status.FAILED
                return@launch
            }
            myFullId = id
            myId = id.take(ID_LEN)
            _status.value = Status.CONNECTED

            // From an online invite: dial the host directly across the network.
            pendingConnectHost?.let { host ->
                RelexicaNet.connect(host)
                pendingConnectHost = null
            }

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

    /** Join via an online invite: join [code], then dial the host [hostId] directly. */
    fun joinByTicket(code: String, hostId: String, name: String, cc: String) {
        if (loop != null) return
        pendingConnectHost = hostId
        join(code, name, cc)
    }

    /** Leave the match and tear the node down. */
    fun leave() {
        loop?.cancel()
        loop = null
        peerMap.clear()
        scoreMap.clear()
        resultMap.clear()
        recordLen = 0
        pendingConnectHost = null
        _peers.value = emptyList()
        _scores.value = emptyList()
        _results.value = emptyList()
        _announcement.value = null
        _record.value = null
        _start.value = null
        _status.value = Status.IDLE
        myId = null
        myFullId = null
        RelexicaNet.leave()
    }

    /** Host: start the match on the shared board [dataUri] (a SharedGameData URI). */
    fun hostStart(dataUri: String) {
        clearRound()
        val at = System.currentTimeMillis() + START_COUNTDOWN_MS
        val o = JSONObject().put("t", "start").put("at", at).put("data", dataUri)
        RelexicaNet.send(o.toString())
        _start.value = StartInfo(dataUri, at)
    }

    /** Clear per-round scores/results so a new match starts clean. */
    private fun clearRound() {
        scoreMap.clear()
        resultMap.clear()
        recordLen = 0
        _scores.value = emptyList()
        _results.value = emptyList()
        _announcement.value = null
        _record.value = null
    }

    /** Broadcast this player's current score, and record it locally so the
     *  scoreboard shows our own lane alongside opponents'. */
    fun sendScore(score: Int) {
        val me = myId ?: return
        scoreMap[me] = ScoreEntry(me, myName, score)
        _scores.value = scoreMap.values.sortedByDescending { it.score }
        val o = JSONObject().put("t", "score").put("id", me).put("name", myName).put("s", score)
        RelexicaNet.send(o.toString())
    }

    /** Broadcast this player's final score at the end of the match. */
    fun sendResult(score: Int) {
        val me = myId ?: return
        resultMap[me] = ScoreEntry(me, myName, score)
        _results.value = resultMap.values.sortedByDescending { it.score }
        val o = JSONObject().put("t", "result").put("id", me).put("name", myName).put("s", score)
        RelexicaNet.send(o.toString())
    }

    /** Announce a long word this player just found (expects [word] of ≥6 letters). */
    fun sendWord(word: String) {
        val me = myId ?: return
        val len = word.length
        val record = len > recordLen
        if (record) {
            recordLen = len
            _record.value = RecordInfo(myName, word, len)
            // Only flash our own word locally when it sets a record (avoid self-spam).
            _announcement.value = Announcement(myName, len, true, mine = true, ts = System.currentTimeMillis())
        }
        val o = JSONObject().put("t", "word").put("id", me).put("name", myName).put("w", word).put("len", len)
        RelexicaNet.send(o.toString())
    }

    /** Clear the consumed start signal (call after launching the game). */
    fun clearStart() {
        _start.value = null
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
                peerMap[id] = Peer(id, o.optString("name", "?"), o.optString("cc", ""), now)
                _peers.value = peerMap.values.sortedBy { it.name.lowercase() }
            }

            "score" -> {
                val id = o.optString("id")
                if (id.isEmpty() || id == myId) return
                scoreMap[id] = ScoreEntry(id, o.optString("name", "?"), o.optInt("s", 0))
                _scores.value = scoreMap.values.sortedByDescending { it.score }
            }

            "start" -> {
                if (_start.value != null) return
                val data = o.optString("data")
                if (data.isNotEmpty()) {
                    clearRound()
                    _start.value = StartInfo(data, o.optLong("at", now))
                }
            }

            "result" -> {
                val id = o.optString("id")
                if (id.isEmpty() || id == myId) return
                resultMap[id] = ScoreEntry(id, o.optString("name", "?"), o.optInt("s", 0))
                _results.value = resultMap.values.sortedByDescending { it.score }
            }

            "word" -> {
                val id = o.optString("id")
                if (id.isEmpty() || id == myId) return
                val name = o.optString("name", "?")
                val word = o.optString("w")
                val len = o.optInt("len", word.length)
                val record = len > recordLen
                if (record) {
                    recordLen = len
                    _record.value = RecordInfo(name, word, len)
                }
                _announcement.value = Announcement(name, len, record, mine = false, ts = System.currentTimeMillis())
            }
        }
    }

    private fun prune(now: Long) {
        val removed = peerMap.entries.removeAll { now - it.value.lastSeen > PEER_TIMEOUT_MS }
        if (removed) _peers.value = peerMap.values.sortedBy { it.name.lowercase() }
    }

    const val ID_LEN = 8
    private const val HELLO_INTERVAL_MS = 1_000L
    private const val POLL_INTERVAL_MS = 500L
    private const val PEER_TIMEOUT_MS = 8_000L
    private const val START_COUNTDOWN_MS = 3_000L
}
