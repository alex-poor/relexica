package com.relexica

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.client.android.encode.QRCodeEncoder
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.relexica.db.GameModeRepository
import com.relexica.game.Game
import com.relexica.net.MatchManager
import com.relexica.net.PlayerIdentity
import com.relexica.net.RelexicaNet
import com.relexica.share.SharedGameData
import com.relexica.ui.theme.RelexicaTheme
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Live p2p multiplayer lobby (M7). Host or join a match by code, see who's
 * connected, and (host) start a shared-board match — both devices launch the
 * same board. Scoring HUD and results come next.
 */
class LiveMatchActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        RelexicaNet.init(this)

        // An online invite opens relexica://match?code=…&host=<node id>.
        val data = intent?.data
        var inviteCode = ""
        var inviteHost: String? = null
        if (data?.scheme == "relexica" && data.host == "match") {
            inviteCode = data.getQueryParameter("code")?.uppercase().orEmpty()
            inviteHost = data.getQueryParameter("host")
        }

        setContent {
            RelexicaTheme {
                LiveMatchScreen(onBack = { finish() }, inviteCode = inviteCode, inviteHost = inviteHost)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveMatchScreen(onBack: () -> Unit, inviteCode: String = "", inviteHost: String? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by MatchManager.status.collectAsState()
    val peers by MatchManager.peers.collectAsState()
    val start by MatchManager.start.collectAsState()

    var name by remember { mutableStateOf(PlayerIdentity.name(ctx)) }
    var code by remember { mutableStateOf(inviteCode) }
    var ticketHost by remember { mutableStateOf(inviteHost) }
    var isHost by remember { mutableStateOf(false) }
    val myRegion = remember { PlayerIdentity.region() }

    // In-app QR scan → parse a relexica://match invite and join by ticket.
    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val uri = result.contents?.let { runCatching { Uri.parse(it) }.getOrNull() }
        if (uri != null && uri.scheme == "relexica" && uri.host == "match") {
            code = uri.getQueryParameter("code")?.uppercase().orEmpty()
            val host = uri.getQueryParameter("host")
            ticketHost = host
            if (host != null && name.isNotBlank()) {
                PlayerIdentity.setName(ctx, name)
                isHost = false
                MatchManager.joinByTicket(code.trim().uppercase(), host, name.trim(), myRegion)
            }
        }
    }
    // True once we launch the game, so leaving the lobby composition doesn't tear
    // the match down from under the game screen.
    var launching by remember { mutableStateOf(false) }
    // Guided setup: choose Host or Join; an invite jumps straight to Join.
    var setupMode by remember { mutableStateOf(if (inviteHost != null) SetupMode.JOIN else SetupMode.CHOOSE) }

    DisposableEffect(Unit) {
        onDispose { if (!launching) MatchManager.leave() }
    }

    // When a start is signalled (host local, or received), launch the shared board.
    LaunchedEffect(start) {
        val s = start ?: return@LaunchedEffect
        launching = true
        withContext(Dispatchers.IO) {
            try {
                val data = SharedGameData.parseGame(Uri.parse(s.dataUri))
                val gameMode = GameModeRepository(ctx.applicationContext).ensureRulesExist(data)
                val intent = Intent("com.relexica.action.NEW_GAME").apply {
                    putExtra("gameMode", gameMode)
                    putExtra("lang", data.language.name)
                    putExtra("board", data.board.toTypedArray())
                    putExtra("multiplayer", true)
                    putExtra("matchStartAt", s.startAt)
                }
                withContext(Dispatchers.Main) { ctx.startActivity(intent) }
            } catch (e: Exception) {
                launching = false
            }
        }
        MatchManager.clearStart()
    }

    // Arriving from an online invite: if we already have a name, join right away.
    LaunchedEffect(Unit) {
        val host = ticketHost
        if (host != null && name.isNotBlank() && status == MatchManager.Status.IDLE) {
            isHost = false
            MatchManager.joinByTicket(code.trim().uppercase(), host, name.trim(), myRegion)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Live Match") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .padding(16.dp)
                .fillMaxSize(),
        ) {
            if (!RelexicaNet.isAvailable()) {
                Text("Live multiplayer isn't available on this device.")
                return@Column
            }

            when (status) {
                MatchManager.Status.IDLE, MatchManager.Status.FAILED -> when (setupMode) {
                    SetupMode.CHOOSE -> ChooseView(
                        name = name,
                        onName = { name = it },
                        onHost = {
                            PlayerIdentity.setName(ctx, name)
                            isHost = true
                            val c = randomCode()
                            code = c
                            MatchManager.join(c, name.trim(), myRegion)
                        },
                        onJoinMode = { setupMode = SetupMode.JOIN },
                    )

                    SetupMode.JOIN -> JoinView(
                        name = name,
                        onName = { name = it },
                        code = code,
                        onCode = { code = it.uppercase() },
                        failed = status == MatchManager.Status.FAILED,
                        onScan = {
                            scanLauncher.launch(
                                ScanOptions()
                                    .setPrompt("Scan a Relexica invite")
                                    .setBeepEnabled(false)
                                    .setOrientationLocked(false),
                            )
                        },
                        onJoin = {
                            PlayerIdentity.setName(ctx, name)
                            isHost = false
                            val c = code.trim().uppercase()
                            val host = ticketHost
                            if (host != null) {
                                MatchManager.joinByTicket(c, host, name.trim(), myRegion)
                            } else {
                                MatchManager.join(c, name.trim(), myRegion)
                            }
                        },
                        onBack = { setupMode = SetupMode.CHOOSE },
                    )
                }

                MatchManager.Status.CONNECTING -> Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(48.dp))
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text("Connecting…")
                }

                MatchManager.Status.CONNECTED -> LobbyView(
                    code = code,
                    myName = name,
                    myId = MatchManager.myId.orEmpty(),
                    myCc = myRegion,
                    peers = peers,
                    isHost = isHost,
                    onStart = { scope.launch { hostStartMatch(ctx) } },
                    onInvite = { shareInvite(ctx, code, MatchManager.myFullId) },
                    onLeave = { MatchManager.leave() },
                )
            }
        }
    }
}

/** Share an online invite link that opens the app straight into this match. */
private fun shareInvite(ctx: android.content.Context, code: String, hostId: String?) {
    if (hostId.isNullOrEmpty()) return
    val link = "relexica://match?code=$code&host=$hostId"
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "Join my Relexica match: $link")
    }
    ctx.startActivity(Intent.createChooser(send, "Invite a player"))
}

/** Host: generate a board for the current game mode and broadcast the start. */
private suspend fun hostStartMatch(ctx: android.content.Context) {
    withContext(Dispatchers.IO) {
        try {
            val language = Util().getSelectedLanguageOrDefault(ctx)
            val gameMode = GameModeRepository(ctx.applicationContext).loadCurrentGameMode() ?: return@withContext
            val game = Game.generateGame(ctx, gameMode, language)
            val board = (0 until game.board.size).map { game.board.elementAt(it) }
            val uri = SharedGameData(board, language, gameMode, SharedGameData.Type.MULTIPLAYER)
                .serialize(SharedGameData.Platform.ANDROID)
                .toString()
            MatchManager.hostStart(uri)
        } catch (e: Exception) {
            // Leave the lobby as-is; the host can retry.
        }
    }
}

private enum class SetupMode { CHOOSE, JOIN }

/** Step 1: your name, then one clear choice — host or join. */
@Composable
private fun ChooseView(
    name: String,
    onName: (String) -> Unit,
    onHost: () -> Unit,
    onJoinMode: () -> Unit,
) {
    Text("Play a live word race with a friend.", style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(24.dp))
    OutlinedTextField(
        value = name,
        onValueChange = onName,
        label = { Text("Your name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(28.dp))
    Button(onClick = onHost, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
        Text("Host a game")
    }
    Text(
        "Start a match and invite a friend",
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 4.dp),
    )
    Spacer(Modifier.height(20.dp))
    androidx.compose.material3.OutlinedButton(
        onClick = onJoinMode,
        enabled = name.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Join a game") }
    Text(
        "Scan an invite or enter a code",
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** Step 2 (join path): scan an invite, or type a code. */
@Composable
private fun JoinView(
    name: String,
    onName: (String) -> Unit,
    code: String,
    onCode: (String) -> Unit,
    failed: Boolean,
    onScan: () -> Unit,
    onJoin: () -> Unit,
    onBack: () -> Unit,
) {
    if (name.isBlank()) {
        OutlinedTextField(
            value = name,
            onValueChange = onName,
            label = { Text("Your name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
    }
    Button(onClick = onScan, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
        Text("Scan invite QR")
    }
    Spacer(Modifier.height(20.dp))
    Text("or enter a match code", style = MaterialTheme.typography.labelMedium)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = code,
        onValueChange = onCode,
        label = { Text("Match code") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    androidx.compose.material3.OutlinedButton(
        onClick = onJoin,
        enabled = name.isNotBlank() && code.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Join with code") }
    if (failed) {
        Spacer(Modifier.height(16.dp))
        Text("Couldn't connect. Check the code and try again.")
    }
    Spacer(Modifier.height(16.dp))
    androidx.compose.material3.TextButton(onClick = onBack) { Text("Back") }
}

@Composable
private fun LobbyView(
    code: String,
    myName: String,
    myId: String,
    myCc: String,
    peers: List<MatchManager.Peer>,
    isHost: Boolean,
    onStart: () -> Unit,
    onInvite: () -> Unit,
    onLeave: () -> Unit,
) {
    if (isHost) {
        Text("Same Wi‑Fi? Share this code", style = MaterialTheme.typography.labelMedium)
    } else {
        Text("Match code", style = MaterialTheme.typography.labelMedium)
    }
    Text(code, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
    if (isHost) {
        Spacer(Modifier.height(12.dp))
        Text("Playing remotely? Scan this, or send the link", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(8.dp))
        val link = "relexica://match?code=$code&host=${MatchManager.myFullId.orEmpty()}"
        val qr = remember(link) {
            runCatching { QRCodeEncoder.encodeAsBitmap(link, 520) }.getOrNull()
        }
        qr?.let {
            androidx.compose.foundation.Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "Invite QR code",
                modifier = Modifier.size(180.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.OutlinedButton(onClick = onInvite) {
            Text("Send invite link")
        }
    }
    Spacer(Modifier.height(20.dp))
    Text(
        "Players (${peers.size + 1})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.height(8.dp))
    PlayerRow(id = myId, name = "$myName (you)", cc = myCc)
    LazyColumn(Modifier.fillMaxWidth()) {
        items(peers) { p -> PlayerRow(id = p.id, name = p.name, cc = p.cc) }
    }
    Spacer(Modifier.height(16.dp))
    if (isHost) {
        Button(onClick = onStart, enabled = peers.isNotEmpty()) { Text("Start match") }
        if (peers.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Waiting for a player to join…", style = MaterialTheme.typography.bodyMedium)
        }
    } else {
        Text("Waiting for the host to start…", style = MaterialTheme.typography.bodyMedium)
    }
    Spacer(Modifier.height(16.dp))
    Button(onClick = onLeave) { Text("Leave") }
}

@Composable
private fun PlayerRow(id: String, name: String, cc: String) {
    val flag = PlayerIdentity.flagEmoji(cc)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(colorForId(id)),
        )
        Spacer(Modifier.size(12.dp))
        val label = if (flag.isNotEmpty()) "$flag  $name" else name
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** A stable, pleasant colour per player, derived from their node id. */
private fun colorForId(id: String): Color {
    val hue = ((id.hashCode().toLong() and 0xffffffffL) % 360L).toFloat()
    return Color.hsv(hue, 0.55f, 0.85f)
}

private fun randomCode(): String {
    // Unambiguous alphabet (no O/0/I/1).
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    return (1..5).map { chars.random() }.joinToString("")
}
