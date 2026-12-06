package com.relexica.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.relexica.net.MatchManager
import com.relexica.ui.theme.RelexicaTheme
import kotlin.math.max

/** Host the live race scoreboard in a legacy View hierarchy (called from Java). */
fun installRaceHud(view: ComposeView) {
    view.setContent { RelexicaTheme { RaceHud() } }
}

/**
 * The in-game multiplayer scoreboard as a visual race: one lane per player, a
 * colour-coded bar that animates toward the leader's score, and a trophy on
 * whoever's ahead. Reads [MatchManager.scores] live.
 */
@Composable
fun RaceHud() {
    val scores by MatchManager.scores.collectAsState()
    if (scores.isEmpty()) return

    val myId = MatchManager.myId
    val topScore = scores.maxOf { it.score }
    val denom = max(1, topScore)
    // Stable lane order so bars grow in place rather than reshuffling.
    val lanes = scores.sortedBy { it.id }

    Box(
        Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xE614213D)) // translucent Forkable navy
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            lanes.forEach { e ->
                Lane(
                    label = if (e.id == myId) "${e.name} (you)" else e.name,
                    score = e.score,
                    fraction = e.score.toFloat() / denom,
                    color = colorForId(e.id),
                    leading = topScore > 0 && e.score == topScore,
                )
            }
        }
    }
}

@Composable
private fun Lane(label: String, score: Int, fraction: Float, color: Color, leading: Boolean) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 500),
        label = "race-bar",
    )
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
            Text(
                (if (leading) "🏆 " else "") + label,
                color = Color.White,
                fontWeight = if (leading) FontWeight.Bold else FontWeight.Normal,
                fontSize = 14.sp,
            )
            Spacer(Modifier.weight(1f))
            Text("$score", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0x33FFFFFF)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(animated)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(color),
            )
        }
    }
}

/** A stable, pleasant colour per player, derived from their id. */
private fun colorForId(id: String): Color {
    val hue = ((id.hashCode().toLong() and 0xffffffffL) % 360L).toFloat()
    return Color.hsv(hue, 0.6f, 0.9f)
}
