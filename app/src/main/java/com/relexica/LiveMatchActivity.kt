package com.relexica

import android.os.Bundle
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.relexica.net.LiveMatch
import com.relexica.net.PlayerIdentity
import com.relexica.net.RelexicaNet
import com.relexica.ui.theme.RelexicaTheme

/**
 * Live p2p multiplayer lobby (M7). Step 1: identity + presence — host or join a
 * match by code and see who else is connected, live, with a name and a flag
 * imputed from each player's locale. Board, scoring and results come later.
 */
class LiveMatchActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        RelexicaNet.init(this)
        setContent {
            RelexicaTheme {
                LiveMatchScreen(onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveMatchScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val match = remember { LiveMatch(scope) }
    val status by match.status.collectAsState()
    val peers by match.peers.collectAsState()

    var name by remember { mutableStateOf(PlayerIdentity.name(ctx)) }
    var code by remember { mutableStateOf("") }
    val myRegion = remember { PlayerIdentity.region() }

    DisposableEffect(Unit) { onDispose { match.leave() } }

    fun start(matchCode: String) {
        PlayerIdentity.setName(ctx, name)
        match.join(matchCode, name.trim(), myRegion)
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
                LiveMatch.Status.IDLE, LiveMatch.Status.FAILED -> SetupView(
                    name = name,
                    onName = { name = it },
                    code = code,
                    onCode = { code = it },
                    failed = status == LiveMatch.Status.FAILED,
                    onHost = {
                        val c = randomCode()
                        code = c
                        start(c)
                    },
                    onJoin = { start(code.trim().uppercase()) },
                )

                LiveMatch.Status.CONNECTING -> Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(48.dp))
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text("Connecting…")
                }

                LiveMatch.Status.CONNECTED -> LobbyView(
                    code = code,
                    myName = name,
                    myId = match.myId.orEmpty(),
                    myCc = myRegion,
                    peers = peers,
                    onLeave = { match.leave() },
                )
            }
        }
    }
}

@Composable
private fun SetupView(
    name: String,
    onName: (String) -> Unit,
    code: String,
    onCode: (String) -> Unit,
    failed: Boolean,
    onHost: () -> Unit,
    onJoin: () -> Unit,
) {
    Text("Play a live match with friends on the same Wi-Fi or over the internet.")
    Spacer(Modifier.height(16.dp))
    OutlinedTextField(
        value = name,
        onValueChange = onName,
        label = { Text("Your name") },
        singleLine = true,
    )
    Spacer(Modifier.height(16.dp))
    OutlinedTextField(
        value = code,
        onValueChange = onCode,
        label = { Text("Match code") },
        singleLine = true,
    )
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onHost, enabled = name.isNotBlank()) { Text("Host new") }
        Button(onClick = onJoin, enabled = name.isNotBlank() && code.isNotBlank()) { Text("Join") }
    }
    if (failed) {
        Spacer(Modifier.height(16.dp))
        Text("Couldn't start the match. Check the code and try again.")
    }
}

@Composable
private fun LobbyView(
    code: String,
    myName: String,
    myId: String,
    myCc: String,
    peers: List<LiveMatch.Peer>,
    onLeave: () -> Unit,
) {
    Text("Match code", style = MaterialTheme.typography.labelMedium)
    Text(code, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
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
    if (peers.isEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text(
            "Waiting for players to join with code $code…",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Spacer(Modifier.height(24.dp))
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
