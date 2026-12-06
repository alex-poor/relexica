package com.serwylo.lexica

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.serwylo.lexica.db.Database
import com.serwylo.lexica.db.GameMode
import com.serwylo.lexica.ui.theme.EyebrowStyle
import com.serwylo.lexica.ui.theme.FkNavy
import com.serwylo.lexica.ui.theme.FkOrange
import com.serwylo.lexica.ui.theme.RelexicaTheme
import kotlinx.coroutines.launch

class NewGameModeActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RelexicaTheme {
                NewGameModeScreen(
                    onBack = { finish() },
                    onSave = { mode -> saveGameMode(mode) },
                )
            }
        }
    }

    private fun saveGameMode(mode: GameMode) {
        Database.writeExecutor.execute {
            Database.get(this).gameModeDao().insert(mode)
            runOnUiThread { finish() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewGameModeScreen(
    onBack: () -> Unit,
    onSave: (GameMode) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var label by remember { mutableStateOf("") }
    var timeText by remember { mutableStateOf("3") }
    var noTimeLimit by remember { mutableStateOf(false) }
    var boardSize by remember { mutableStateOf(16) }
    var minWordLength by remember { mutableStateOf(3) }
    var scoreType by remember { mutableStateOf(GameMode.SCORE_WORDS) }
    var hintCount by remember { mutableStateOf(false) }
    var hintColour by remember { mutableStateOf(false) }

    fun error(msg: String) = scope.launch { snackbar.showMessage(msg) }

    fun save() {
        if (label.isBlank()) { error("Please give this mode a name."); return }
        val timeLimitSeconds: Int
        if (noTimeLimit) {
            timeLimitSeconds = 0
        } else {
            val minutes = timeText.toIntOrNull()
            if (minutes == null) { error("Time limit must be set."); return }
            if (minutes <= 0) { error("Time limit is too short."); return }
            if (minutes * 60 > MAX_TIME_LIMIT_SECONDS) { error("Time limit is too large."); return }
            timeLimitSeconds = minutes * 60
        }
        val hintMode = when {
            hintCount && hintColour -> "hint_both"
            hintColour -> "hint_colour"
            hintCount -> "tile_count"
            else -> "hint_none"
        }
        onSave(
            GameMode(
                gameModeId = 0,
                type = GameMode.Type.CUSTOM,
                customLabel = label.trim(),
                boardSize = boardSize,
                timeLimitSeconds = timeLimitSeconds,
                minWordLength = minWordLength,
                scoreType = scoreType,
                hintMode = hintMode,
            )
        )
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("New game mode", fontWeight = FontWeight(700)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { save() }) {
                        Icon(Icons.Rounded.Check, contentDescription = "Save")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FkNavy,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            ToggleRow("No time limit", noTimeLimit) { noTimeLimit = it }
            if (!noTimeLimit) {
                OutlinedTextField(
                    value = timeText,
                    onValueChange = { timeText = it.filter(Char::isDigit) },
                    label = { Text("Time limit (minutes)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Segmented(
                eyebrow = "BOARD SIZE",
                options = listOf(16 to "4×4", 25 to "5×5", 36 to "6×6"),
                selected = boardSize,
                onSelect = { boardSize = it },
            )
            Segmented(
                eyebrow = "MINIMUM WORD LENGTH",
                options = listOf(3 to "3", 4 to "4", 5 to "5", 6 to "6"),
                selected = minWordLength,
                onSelect = { minWordLength = it },
            )
            Segmented(
                eyebrow = "SCORING",
                options = listOf(
                    GameMode.SCORE_WORDS to "Word length",
                    GameMode.SCORE_LETTERS to "Letter points",
                ),
                selected = scoreType,
                onSelect = { scoreType = it },
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("HINTS", style = EyebrowStyle, color = colors.onSurfaceVariant)
                ToggleRow("Show tile counts", hintCount) { hintCount = it }
                ToggleRow("Highlight usable letters", hintColour) { hintColour = it }
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { save() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                ),
            ) {
                Text("Create mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight(700))
            }
        }
    }
}

private suspend fun SnackbarHostState.showMessage(msg: String) {
    currentSnackbarData?.dismiss()
    showSnackbar(msg)
}

@Composable
private fun <T> Segmented(
    eyebrow: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(eyebrow, style = EyebrowStyle, color = colors.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, text) ->
                val isSelected = value == selected
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) colors.primaryContainer else colors.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .weight(1f)
                        .selectable(selected = isSelected, onClick = { onSelect(value) }),
                ) {
                    Row(
                        Modifier.padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight(if (isSelected) 700 else 500),
                            color = if (isSelected) FkOrange else colors.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

private const val MAX_TIME_LIMIT_SECONDS = 2592000
