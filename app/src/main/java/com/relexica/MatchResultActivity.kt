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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.relexica.net.MatchManager
import com.relexica.ui.theme.RelexicaTheme
import kotlinx.coroutines.delay

/** End-of-match results: final scores and the winner (M7, step 5). */
class MatchResultActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RelexicaTheme {
                MatchResultScreen(onDone = { finish() })
            }
        }
    }
}

@Composable
private fun MatchResultScreen(onDone: () -> Unit) {
    val results by MatchManager.results.collectAsState()
    val record by MatchManager.record.collectAsState()
    val myId = MatchManager.myId

    // Don't declare a winner until the opponents' finals are in, but don't wait
    // forever for someone who left.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(8000)
        settled = true
    }
    val ready = results.size >= 2 || settled

    Scaffold { pad ->
        Column(
            Modifier
                .padding(pad)
                .padding(24.dp)
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            Text("Match result", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(16.dp))

            if (!ready && results.size < 2) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Waiting for the other player's score…")
            } else {
                val top = results.maxByOrNull { it.score }
                val tie = top != null && results.count { it.score == top.score } > 1
                val banner = when {
                    top == null -> "Match over"
                    tie -> "It's a tie!"
                    top.id == myId -> "You win! 🏆"
                    else -> "${top.name} wins 🏆"
                }
                Text(banner, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(24.dp))
                results.forEachIndexed { i, e ->
                    val you = if (e.id == myId) "  (you)" else ""
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${i + 1}.  ${e.name}$you", style = MaterialTheme.typography.bodyLarge)
                        Text("${e.score}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                    }
                }

                record?.let { r ->
                    Spacer(Modifier.height(24.dp))
                    Text("Longest word", style = MaterialTheme.typography.labelMedium)
                    Text(
                        "${r.word.uppercase()} (${r.len})",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("by ${r.name}", style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(Modifier.weight(1f))
            Button(onClick = onDone, Modifier.fillMaxWidth()) { Text("Done") }
            Spacer(Modifier.height(8.dp))
        }
    }
}
