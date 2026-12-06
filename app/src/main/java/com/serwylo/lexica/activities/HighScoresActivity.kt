package com.serwylo.lexica.activities

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.LiveData
import com.serwylo.lexica.R
import com.serwylo.lexica.Util
import com.serwylo.lexica.db.GameMode
import com.serwylo.lexica.db.GameModeRepository
import com.serwylo.lexica.db.Result
import com.serwylo.lexica.db.ResultRepository
import com.serwylo.lexica.lang.Language
import com.serwylo.lexica.lang.LanguageLabel
import com.serwylo.lexica.ui.theme.EyebrowStyle
import com.serwylo.lexica.ui.theme.FkNavy
import com.serwylo.lexica.ui.theme.FkOrange
import com.serwylo.lexica.ui.theme.RelexicaTheme
import kotlin.concurrent.thread

class HighScoresActivity : AppCompatActivity() {

    private val gameModeRepo by lazy { GameModeRepository(applicationContext) }
    private val resultRepo by lazy { ResultRepository(applicationContext) }
    private val languages = Language.allLanguages.values.toList()

    private var modes by mutableStateOf<List<GameMode>>(emptyList())
    private var results by mutableStateOf<List<Result>>(emptyList())
    private var selLang by mutableStateOf<Language?>(null)
    private var selMode by mutableStateOf<GameMode?>(null)
    private var resultsSource: LiveData<List<Result>>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        selLang = Util().getSelectedLanguageOrDefault(this)

        gameModeRepo.all().observe(this) { m ->
            modes = m
            if (selMode == null) {
                thread {
                    val current = gameModeRepo.loadCurrentGameMode()
                    runOnUiThread {
                        selMode = current ?: m.firstOrNull()
                        reload()
                    }
                }
            }
        }

        setContent {
            RelexicaTheme {
                HighScoresScreen(
                    languages = languages,
                    modes = modes,
                    selectedLanguage = selLang,
                    selectedMode = selMode,
                    results = results,
                    languageLabel = { LanguageLabel.getLabel(this, it) },
                    modeLabel = { it.label(this) },
                    onSelectLanguage = { selLang = it; reload() },
                    onSelectMode = { selMode = it; reload() },
                    onViewFoundWords = { startActivity(Intent(this, FoundWordsActivity::class.java)) },
                    onBack = { finish() },
                )
            }
        }
    }

    private fun reload() {
        val m = selMode ?: return
        val l = selLang ?: return
        resultsSource?.removeObservers(this)
        val src = resultRepo.top10(m, l)
        resultsSource = src
        src.observe(this) { results = it }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HighScoresScreen(
    languages: List<Language>,
    modes: List<GameMode>,
    selectedLanguage: Language?,
    selectedMode: GameMode?,
    results: List<Result>,
    languageLabel: (Language) -> String,
    modeLabel: (GameMode) -> String,
    onSelectLanguage: (Language) -> Unit,
    onSelectMode: (GameMode) -> Unit,
    onViewFoundWords: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = { Text("High scores", fontWeight = FontWeight(700)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onViewFoundWords) {
                        Icon(Icons.Rounded.ListAlt, contentDescription = "View found words")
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
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Dropdown(
                    modifier = Modifier.weight(1f),
                    eyebrow = "WORDS",
                    current = selectedLanguage?.let(languageLabel) ?: "",
                    options = languages,
                    optionLabel = languageLabel,
                    onSelect = onSelectLanguage,
                )
                Dropdown(
                    modifier = Modifier.weight(1f),
                    eyebrow = "MODE",
                    current = selectedMode?.let(modeLabel) ?: "",
                    options = modes,
                    optionLabel = modeLabel,
                    onSelect = onSelectMode,
                )
            }
            Spacer(Modifier.height(16.dp))
            if (results.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No scores yet — play a game!",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(results) { index, result ->
                        ResultRow(rank = index + 1, result = result)
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> Dropdown(
    modifier: Modifier = Modifier,
    eyebrow: String,
    current: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(eyebrow, style = EyebrowStyle, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        current,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    Icon(Icons.Rounded.ArrowDropDown, null, tint = colors.onSurfaceVariant)
                }
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun ResultRow(rank: Int, result: Result) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = CircleShape, color = colors.primaryContainer) {
                Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "$rank",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight(700),
                        color = FkOrange,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        result.score.toString(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight(800),
                        color = colors.onSurface,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        pluralStringResource(
                            R.plurals.max_score_points_suffix,
                            result.maxScore.toInt(),
                            result.maxScore.toInt(),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Text(
                    pluralStringResource(
                        R.plurals.num_found_words_out_of_total,
                        result.maxNumWords,
                        result.numWords,
                        result.maxNumWords,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}
