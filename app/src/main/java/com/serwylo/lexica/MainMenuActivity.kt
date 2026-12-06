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
package com.serwylo.lexica

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.serwylo.lexica.activities.HighScoresActivity
import com.serwylo.lexica.activities.NewMultiplayerActivity
import com.serwylo.lexica.db.Database
import com.serwylo.lexica.db.GameMode
import com.serwylo.lexica.db.GameModeRepository
import com.serwylo.lexica.db.Result
import com.serwylo.lexica.db.ResultRepository
import com.serwylo.lexica.db.migration.MigrateHighScoresFromPreferences
import com.serwylo.lexica.lang.Language
import com.serwylo.lexica.lang.LanguageLabel
import com.serwylo.lexica.ui.MainMenuScreen
import com.serwylo.lexica.ui.theme.RelexicaTheme
import kotlin.concurrent.thread

class MainMenuActivity : AppCompatActivity() {

    private var state by mutableStateOf(MenuState())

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
        android.util.Log.i("Relexica", "p2p native: " + (com.serwylo.lexica.net.RelexicaNet.version() ?: "unavailable"))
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
                    onSettings = {
                        startActivity(
                            Intent("com.serwylo.lexica.action.CONFIGURE")
                                .setClassName(packageName, "com.serwylo.lexica.SettingsActivity")
                        )
                    },
                    onHighScores = { startActivity(Intent(this, HighScoresActivity::class.java)) },
                    onAbout = {
                        startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/lexica/lexica"))
                        )
                    },
                )
            }
        }
        Changelog.show(this)
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun startNewGame() {
        val mode = state.gameMode ?: return
        val lang = state.language ?: return
        startActivity(
            Intent("com.serwylo.lexica.action.NEW_GAME").apply {
                putExtra("gameMode", mode)
                putExtra("lang", lang.name)
            }
        )
    }

    private fun resumeGame() {
        startActivity(Intent("com.serwylo.lexica.action.RESTORE_GAME"))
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
