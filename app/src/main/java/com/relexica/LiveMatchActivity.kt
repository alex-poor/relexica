package com.relexica

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.relexica.net.RelexicaNet
import com.relexica.ui.theme.RelexicaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Minimal live p2p lobby (M7): host or join a match by code over p2panda-net
 * gossip, then exchange events. Proves the transport end-to-end between two
 * devices ahead of wiring it into the game board/scores.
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

    override fun onDestroy() {
        super.onDestroy()
        // Leave the match when the screen goes away so the node is torn down.
        RelexicaNet.leave()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveMatchScreen(onBack: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var nodeId by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    val log = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()

    fun join(raw: String) {
        val c = raw.trim().uppercase()
        if (c.isBlank()) return
        status = "connecting…"
        scope.launch {
            val id = withContext(Dispatchers.IO) { RelexicaNet.joinMatch(c) }
            if (id == null || id.startsWith("error")) {
                status = id ?: "unavailable"
            } else {
                nodeId = id
                status = "in match “$c”"
            }
        }
    }

    // Drain received events once a second while in a match.
    LaunchedEffect(nodeId) {
        if (nodeId != null) {
            while (true) {
                val events = withContext(Dispatchers.IO) { RelexicaNet.poll() }
                if (events.isNotEmpty()) log.addAll(events)
                delay(1000)
            }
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

            if (nodeId == null) {
                Text("Host a match and share the code, or enter a friend's code.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Match code") },
                    singleLine = true,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = {
                        val c = randomCode()
                        code = c
                        join(c)
                    }) { Text("Host new") }
                    Button(onClick = { join(code) }, enabled = code.isNotBlank()) {
                        Text("Join")
                    }
                }
                if (status.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text(status)
                }
            } else {
                Text("Code: $code", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text("You: ${nodeId!!.take(8)}")
                Text(status, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { RelexicaNet.send("ping ${nodeId!!.take(8)}") }
                        }
                    }) { Text("Send ping") }
                    Button(onClick = {
                        RelexicaNet.leave()
                        nodeId = null
                        log.clear()
                        status = ""
                    }) { Text("Leave") }
                }
                Spacer(Modifier.height(16.dp))
                Text("Received", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                LazyColumn(Modifier.fillMaxWidth()) {
                    items(log) { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}

private fun randomCode(): String {
    // Unambiguous alphabet (no O/0/I/1).
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    return (1..5).map { chars.random() }.joinToString("")
}
