package com.relexica.activities

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.zxing.client.android.encode.QRCodeEncoder
import com.relexica.R
import com.relexica.Util
import com.relexica.db.GameMode
import com.relexica.db.GameModeRepository
import com.relexica.game.Game
import com.relexica.lang.Language
import com.relexica.share.SharedGameData
import com.relexica.share.SharedGameDataHumanReadable
import com.relexica.ui.theme.EyebrowStyle
import com.relexica.ui.theme.FkNavy
import com.relexica.ui.theme.FkOrange
import com.relexica.ui.theme.RelexicaTheme
import com.relexica.view.GameDetailsView
import kotlin.concurrent.thread

/**
 * "Share a board" (asynchronous challenge): generate a board and hand it to a friend via a
 * link / QR so both play the identical grid and compare scores afterwards. Distinct from the
 * live p2p race in [com.relexica.LiveMatchActivity]. Rebuilt in Compose (Forkable branding) to
 * match the rest of the modernised UI; edge-to-edge insets are handled by the Compose layout.
 */
class NewMultiplayerActivity : AppCompatActivity() {

    data class MpUi(
        val loading: Boolean = true,
        val gameMode: GameMode? = null,
        val language: Language? = null,
        val numWords: Int = 0,
        val appQr: ImageBitmap? = null,
        val webQr: ImageBitmap? = null,
        val showWeb: Boolean = false,
    )

    private var ui by mutableStateOf(MpUi())

    // Held for building the share / start-game intents.
    private var board: List<String> = emptyList()
    private var appUri: String = ""
    private var webUri: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            RelexicaTheme {
                NewMultiplayerScreen(
                    ui = ui,
                    onBack = { finish() },
                    onRefresh = { ui.gameMode?.let { generate(it, announce = true) } },
                    onToggleWeb = { ui = ui.copy(showWeb = it) },
                    onShare = ::share,
                    onStart = ::startGame,
                )
            }
        }

        thread {
            val mode = GameModeRepository(applicationContext).loadCurrentGameMode()
                ?: error("No game mode present; database migrations should have run before this screen.")
            generate(mode, announce = false)
        }
    }

    /** (Re)generate a board for [gameMode] and build the QR codes off the main thread. */
    private fun generate(gameMode: GameMode, announce: Boolean) {
        thread {
            val language = Util().getSelectedLanguageOrDefault(this)
            val game = Game.generateGame(this, gameMode, language)
            val letters = (0 until game.board.size).map { game.board.elementAt(it) }

            val shared = SharedGameData(letters, language, gameMode, SharedGameData.Type.MULTIPLAYER)
            val app = shared.serialize(SharedGameData.Platform.ANDROID).toString()
            val web = shared.serialize(SharedGameData.Platform.WEB).toString()

            val px = 640
            val appBmp: Bitmap = QRCodeEncoder.encodeAsBitmap(app, px)
            val webBmp: Bitmap = QRCodeEncoder.encodeAsBitmap(web, px)

            board = letters
            appUri = app
            webUri = web

            runOnUiThread {
                ui = ui.copy(
                    loading = false,
                    gameMode = gameMode,
                    language = language,
                    numWords = game.maxWordCount,
                    appQr = appBmp.asImageBitmap(),
                    webQr = webBmp.asImageBitmap(),
                )
                if (announce) {
                    Toast.makeText(this, R.string.dialog_refresh_confirmation_message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun share() {
        val mode = ui.gameMode ?: return
        val language = ui.language ?: return
        val humanReadable = SharedGameDataHumanReadable(board, mode, language).serialize(applicationContext)
        val text = """
${getString(R.string.invite__multiplayer__description)}

$appUri

${getString(R.string.invite__dont_have_lexica_installed)}

${getString(R.string.invite__dont_have_lexica_installed_web)}

$webUri

${getString(R.string.invite__multiplayer__game_offline)}

$humanReadable
""".trim()

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(sendIntent, getString(R.string.send_multiplayer_invite_to)))
    }

    private fun startGame() {
        val mode = ui.gameMode ?: return
        val language = ui.language ?: return
        startActivity(
            Intent("com.relexica.action.NEW_GAME").apply {
                putExtra("gameMode", mode)
                putExtra("lang", language.name)
                putExtra("board", board.toTypedArray())
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_TASK_ON_HOME
            }
        )
        finish()
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun NewMultiplayerScreen(
    ui: NewMultiplayerActivity.MpUi,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleWeb: (Boolean) -> Unit,
    onShare: () -> Unit,
    onStart: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.multiplayer), fontWeight = FontWeight(700)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FkNavy,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            )
        },
    ) { padding ->
        // Capture to locals so the non-null smart-cast holds inside the AndroidView closures.
        val mode = ui.gameMode
        val language = ui.language
        if (ui.loading || mode == null || language == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator(color = FkOrange) }
            return@Scaffold
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ---- Board / game-mode summary --------------------------------------
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("THIS BOARD", style = EyebrowStyle, color = colors.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    AndroidView(
                        factory = { ctx ->
                            GameDetailsView(ctx).apply {
                                setGameMode(mode)
                                setLanguage(language)
                            }
                        },
                        update = {
                            it.setGameMode(mode)
                            it.setLanguage(language)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(14.dp))
                    // Words available — tap to shuffle to a fresh board.
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FkOrange.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onRefresh),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = FkOrange, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                pluralStringResource(
                                    R.plurals.num_available_words_in_game__tap_to_refresh,
                                    ui.numWords,
                                    ui.numWords,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // ---- QR code --------------------------------------------------------
            val qr = if (ui.showWeb) ui.webQr else ui.appQr
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (qr != null) {
                        Image(
                            bitmap = qr,
                            contentDescription = stringResource(R.string.multiplayer__qr_code__accessible_description),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    SegmentedToggle(
                        leftLabel = stringResource(R.string.multiplayer__toggle_qr_app),
                        rightLabel = stringResource(R.string.multiplayer__toggle_qr_web),
                        rightSelected = ui.showWeb,
                        onSelect = onToggleWeb,
                    )
                }
            }

            // ---- Share ----------------------------------------------------------
            OutlinedButton(
                onClick = onShare,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.Rounded.Share, null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.multiplayer__share_invites), style = MaterialTheme.typography.titleMedium)
            }

            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.multiplayer__start_when_ready),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )

            // ---- Start ----------------------------------------------------------
            Button(
                onClick = onStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                ),
            ) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.multiplayer__start_game),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight(800),
                )
            }
        }
    }
}

/** A two-option pill toggle (App | Web) for which QR payload to show. */
@Composable
private fun SegmentedToggle(
    leftLabel: String,
    rightLabel: String,
    rightSelected: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = FkNavy.copy(alpha = 0.06f),
    ) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ToggleChip(leftLabel, selected = !rightSelected) { onSelect(false) }
            ToggleChip(rightLabel, selected = rightSelected) { onSelect(true) }
        }
    }
}

@Composable
private fun ToggleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) FkNavy else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight(700),
            color = if (selected) Color.White else FkNavy,
        )
    }
}
