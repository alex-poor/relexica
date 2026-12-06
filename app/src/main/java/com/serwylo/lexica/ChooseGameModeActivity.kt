package com.serwylo.lexica

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.serwylo.lexica.db.Database
import com.serwylo.lexica.db.GameMode
import com.serwylo.lexica.db.GameModeRepository
import com.serwylo.lexica.ui.theme.FkNavy
import com.serwylo.lexica.ui.theme.FkOrange
import com.serwylo.lexica.ui.theme.RelexicaTheme
import com.serwylo.lexica.view.GameDetailsView
import kotlin.concurrent.thread

class ChooseGameModeActivity : AppCompatActivity() {

    private val repo by lazy { GameModeRepository(applicationContext) }
    private var currentModeId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        thread { currentModeId = repo.loadCurrentGameMode()?.gameModeId }
        setContent {
            RelexicaTheme {
                ChooseGameModeScreen(
                    modesLive = Database.get(applicationContext).gameModeDao().getAllGameModes(),
                    currentModeId = currentModeId,
                    label = { it.label(this) },
                    description = { it.description(this) },
                    onBack = { finish() },
                    onAdd = { startActivity(Intent(this, NewGameModeActivity::class.java)) },
                    onSelect = { mode ->
                        currentModeId = mode.gameModeId
                        thread { repo.saveCurrentGameMode(mode) }
                    },
                    onDelete = { mode ->
                        Database.writeExecutor.execute { repo.deleteGameMode(mode) }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChooseGameModeScreen(
    modesLive: androidx.lifecycle.LiveData<List<GameMode>>,
    currentModeId: Long?,
    label: (GameMode) -> String,
    description: (GameMode) -> String,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onSelect: (GameMode) -> Unit,
    onDelete: (GameMode) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val modes by modesLive.observeAsState(emptyList())
    var pendingDelete by remember { mutableStateOf<GameMode?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Game mode", fontWeight = FontWeight(700)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onAdd) {
                        Icon(Icons.Rounded.Add, contentDescription = "New game mode")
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(modes) { mode ->
                GameModeRow(
                    title = label(mode),
                    description = description(mode),
                    isSelected = mode.gameModeId == currentModeId,
                    canDelete = mode.type == GameMode.Type.CUSTOM,
                    gameMode = mode,
                    onClick = { onSelect(mode) },
                    onLongClick = { if (mode.type == GameMode.Type.CUSTOM) pendingDelete = mode },
                )
            }
        }
    }

    val toDelete = pendingDelete
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.button_delete)) },
            text = { Text(stringResource(R.string.delete_custom_game_mode, toDelete.customLabel ?: "")) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(toDelete)
                    pendingDelete = null
                }) { Text(stringResource(R.string.button_delete), color = FkOrange) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.button_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GameModeRow(
    title: String,
    description: String,
    isSelected: Boolean,
    canDelete: Boolean,
    gameMode: GameMode,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) colors.primaryContainer else colors.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight(600),
                        color = colors.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                if (isSelected) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = FkOrange,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            if (isSelected) {
                Spacer(Modifier.height(12.dp))
                AndroidView(
                    factory = { ctx -> GameDetailsView(ctx).apply { setGameMode(gameMode) } },
                    update = { it.setGameMode(gameMode) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
