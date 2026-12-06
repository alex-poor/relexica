package com.relexica.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.relexica.ui.theme.EyebrowStyle
import com.relexica.ui.theme.FkBlue
import com.relexica.ui.theme.FkOrange

/**
 * Relexica home screen — a fresh, Forkable-branded layout (navy ground, orange/blue
 * fork-tine accents, Figtree type). Deliberately NOT a reskin of upstream Lexica.
 */
@Composable
fun MainMenuScreen(
    bestScore: Int,
    gameModeLabel: String,
    wordListLabel: String,
    hasSavedGame: Boolean,
    onNewGame: () -> Unit,
    onResume: () -> Unit,
    onPickGameMode: () -> Unit,
    onPickWordList: () -> Unit,
    onMultiplayer: () -> Unit,
    onLiveMatch: () -> Unit,
    onSettings: () -> Unit,
    onHighScores: () -> Unit,
    onAbout: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 28.dp, vertical = 24.dp),
        ) {
            // ---- Wordmark + fork-tine accent -------------------------------------
            ForkTines()
            Spacer(Modifier.height(16.dp))
            Text(
                text = "RELEXICA",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight(800),
                letterSpacing = (-1).sp,
                color = colors.onBackground,
            )
            Text(
                text = "FIND EVERY WORD",
                style = EyebrowStyle,
                color = colors.onSurfaceVariant,
            )

            Spacer(Modifier.height(28.dp))

            // ---- Best score ------------------------------------------------------
            StatCard(bestScore = bestScore, onClick = onHighScores)

            Spacer(Modifier.height(16.dp))

            // ---- Selectors: game mode + word list --------------------------------
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SelectorPill(
                    modifier = Modifier.weight(1f),
                    eyebrow = "MODE",
                    value = gameModeLabel,
                    icon = { Icon(Icons.Rounded.Tune, null, tint = FkOrange) },
                    onClick = onPickGameMode,
                )
                SelectorPill(
                    modifier = Modifier.weight(1f),
                    eyebrow = "WORDS",
                    value = wordListLabel,
                    icon = { Icon(Icons.Rounded.Translate, null, tint = FkBlue) },
                    onClick = onPickWordList,
                )
            }

            // ---- Push primary action to the bottom -------------------------------
            Spacer(Modifier.weight(1f))

            if (hasSavedGame) {
                OutlinedButton(
                    onClick = onResume,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Rounded.History, null)
                    Spacer(Modifier.width(10.dp))
                    Text("Resume game", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(12.dp))
            }

            Button(
                onClick = onNewGame,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                ),
            ) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    "New Game",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight(800),
                )
            }

            Spacer(Modifier.height(16.dp))

            // ---- Utility row -----------------------------------------------------
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UtilityButton(Icons.Rounded.Groups, "Multiplayer", onMultiplayer)
                UtilityButton(Icons.Rounded.Wifi, "Live Match", onLiveMatch)
                UtilityButton(Icons.Rounded.Settings, "Settings", onSettings)
                UtilityButton(Icons.Rounded.Info, "About", onAbout)
            }
        }
    }
}

@Composable
private fun ForkTines() {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .size(width = 36.dp, height = 6.dp)
                .clip(CircleShape)
                .background(FkOrange)
        )
        Box(
            Modifier
                .size(width = 20.dp, height = 6.dp)
                .clip(CircleShape)
                .background(FkBlue)
        )
    }
}

@Composable
private fun StatCard(bestScore: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("BEST SCORE", style = EyebrowStyle, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(
                    bestScore.toString(),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight(800),
                    color = colors.onSurface,
                )
            }
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(FkOrange.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("★", fontSize = 26.sp, color = FkOrange)
            }
        }
    }
}

@Composable
private fun SelectorPill(
    modifier: Modifier = Modifier,
    eyebrow: String,
    value: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        tonalElevation = 1.dp,
        modifier = modifier,
    ) {
        Column(Modifier.padding(16.dp)) {
            icon()
            Spacer(Modifier.height(10.dp))
            Text(eyebrow, style = EyebrowStyle, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun UtilityButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = label, tint = colors.onSurfaceVariant)
        }
        Text(
            label,
            style = EyebrowStyle.copy(fontSize = 11.sp, letterSpacing = 1.sp),
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
