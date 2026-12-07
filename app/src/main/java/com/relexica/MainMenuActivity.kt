/*
 *  Copyright (C) 2008-2009 Rev. Johnny Healey <rev.null@gmail.com>
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.relexica

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.relexica.activities.HighScoresActivity
import com.relexica.activities.NewMultiplayerActivity
import com.relexica.db.Database
import com.relexica.db.GameMode
import com.relexica.db.GameModeRepository
import com.relexica.db.Result
import com.relexica.db.ResultRepository
import com.relexica.db.migration.MigrateHighScoresFromPreferences
import com.relexica.lang.Language
import com.relexica.lang.LanguageLabel
import com.relexica.ui.MainMenuScreen
import com.relexica.ui.theme.RelexicaTheme
import kotlin.concurrent.thread

class MainMenuActivity : AppCompatActivity() {

    private var state by mutableStateOf(MenuState())

    /** The "theme" preference value this activity was built with, so a change made in
     *  Settings (e.g. light→dark) can be detected on return and the screen rebuilt. */
    private var appliedTheme: String? = null

    private data class MenuState(
        val bestScore: Int = 0,
        val gameModeLabel: String = "",
        val wordListLabel: String = "",
        val hasSavedGame: Boolean = false,
        val gameMode: GameMode? = null,
        val language: Language? = null,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        appliedTheme = currentThemePref()
        // Hand the native p2p stack Android's Context at startup (no-op if the
        // library is unavailable). The match flow calls joinMatch() when needed.
        com.relexica.net.RelexicaNet.init(this)
        setContent {
            RelexicaTheme {
                val s = state
                MainMenuScreen(
                    bestScore = s.bestScore,
                    gameModeLabel = s.gameModeLabel,
                    wordListLabel = s.wordListLabel,
                    hasSavedGame = s.hasSavedGame,
                    onNewGame = ::startNewGame,
                    onResume = ::resumeGame,
                    onPickGameMode = { startActivity(Intent(this, ChooseGameModeActivity::class.java)) },
                    onPickWordList = { startActivity(Intent(this, ChooseLexiconActivity::class.java)) },
                    onMultiplayer = { startActivity(Intent(this, NewMultiplayerActivity::class.java)) },
                    onLiveMatch = { startActivity(Intent(this, LiveMatchActivity::class.java)) },
                    onSettings = {
                        startActivity(
                            Intent("com.relexica.action.CONFIGURE")
                                .setClassName(packageName, "com.relexica.SettingsActivity")
                        )
                    },
                    onHighScores = { startActivity(Intent(this, HighScoresActivity::class.java)) },
                    onAbout = {
                        startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/alex-poor/relexica"))
                        )
                    },
                )
            }
        }
        Changelog.show(this)
    }

    override fun onResume() {
        super.onResume()
        // The Compose theme is read once when the content is set, but this activity stays
        // in the back stack while Settings changes the theme. Rebuild if it changed so the
        // home screen (and its edge-to-edge system-bar colours) follow the new theme.
        if (appliedTheme != null && appliedTheme != currentThemePref()) {
            recreate()
            return
        }
        load()
    }

    private fun currentThemePref(): String =
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(this)
            .getString(ThemeManager.PREFERENCE_NAME, ThemeManager.THEME_LIGHT)
            ?: ThemeManager.THEME_LIGHT

    private fun startNewGame() {
        val mode = state.gameMode ?: return
        val lang = state.language ?: return
        startActivity(
            Intent("com.relexica.action.NEW_GAME").apply {
                putExtra("gameMode", mode)
                putExtra("lang", lang.name)
            }
        )
    }

    private fun resumeGame() {
        startActivity(Intent("com.relexica.action.RESTORE_GAME"))
    }

    private fun load() {
        thread {
            // Force migrations to run before querying (default game modes must exist).
            val db = Database.get(this)
            db.openHelper.readableDatabase

            val language = Util().getSelectedLanguageOrDefault(this)
            val gameModeRepository = GameModeRepository(applicationContext)
            val resultRepository = ResultRepository(this)

            if (!gameModeRepository.hasGameModes()) {
                MigrateHighScoresFromPreferences(this)
                    .initialiseDb(db.gameModeDao(), db.resultDao())
            }

            val gameMode: GameMode = gameModeRepository.loadCurrentGameMode() ?: return@thread
            val highScore: Result? = resultRepository.findHighScore(gameMode, language)
            val hasSaved = GameSaverPersistent(this).hasSavedGame()

            runOnUiThread {
                state = MenuState(
                    bestScore = (highScore?.score ?: 0L).toInt(),
                    gameModeLabel = gameMode.label(this).toString(),
                    wordListLabel = LanguageLabel.getLabel(this, language).toString(),
                    hasSavedGame = hasSaved,
                    gameMode = gameMode,
                    language = language,
                )
            }
        }
    }
}
