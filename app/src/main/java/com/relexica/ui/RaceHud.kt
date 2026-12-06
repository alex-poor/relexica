package com.relexica.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    val secs by MatchManager.secondsRemaining.collectAsState()
    val announcement by MatchManager.announcement.collectAsState()
    if (scores.isEmpty() && secs < 0) return

    val myId = MatchManager.myId
    val topScore = if (scores.isEmpty()) 0 else scores.maxOf { it.score }
    val denom = max(1, topScore)
    // Stable lane order so bars grow in place rather than reshuffling.
    val lanes = scores.sortedBy { it.id }

    Column(Modifier.fillMaxWidth().padding(12.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xE614213D)) // translucent Forkable navy
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (secs >= 0) Countdown(secs)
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
        AnnouncementBanner(announcement)
    }
}

@Composable
private fun Countdown(secs: Int) {
    val urgent = secs in 0..10
    val mm = secs / 60
    val ss = secs % 60
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "TIME LEFT",
            color = Color(0xFFBFC8DA),
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
        )
        Spacer(Modifier.weight(1f))
        Text(
            if (urgent) "$secs" else "%d:%02d".format(mm, ss),
            color = if (urgent) Color(0xFFF26B1D) else Color.White, // Forkable orange when urgent
            fontWeight = FontWeight.Bold,
            fontSize = if (urgent) 24.sp else 18.sp,
        )
    }
}

@Composable
private fun AnnouncementBanner(a: MatchManager.Announcement?) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(a?.ts) {
        if (a != null) {
            visible = true
            kotlinx.coroutines.delay(2800)
            visible = false
        }
    }
    AnimatedVisibility(visible = visible && a != null, enter = fadeIn(), exit = fadeOut()) {
        val text = when {
            a == null -> ""
            a.record && a.mine -> "🏆 You set the record: ${a.word.uppercase()} (${a.len})"
            a.record -> "🏆 ${a.name} set the record: ${a.word.uppercase()} (${a.len})"
            else -> "🔥 ${a.name}: ${a.word.uppercase()} (${a.len})"
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xE6F26B1D)) // Forkable orange
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
