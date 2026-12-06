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

package com.relexica;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.app.NavUtils;

import com.relexica.activities.score.ScoreActivity;
import com.relexica.db.Database;
import com.relexica.db.GameMode;
import com.relexica.db.ResultRepository;
import com.relexica.game.Game;
import com.relexica.lang.Language;
import com.relexica.net.MatchManager;
import com.relexica.view.LexicaView;

public class GameActivity extends AppCompatActivity implements Synchronizer.Finalizer {

    protected static final String TAG = "PlayLexica";

    private Synchronizer synch;
    private Game game;
    private FrameLayout gameWrapper;
    private Toolbar toolbar;

    // Live multiplayer (M7): broadcast our score and show opponents' live.
    private boolean multiplayer;
    private long matchStartAt;
    private TextView countdownOverlay;
    private boolean countingDown;
    private final java.util.HashSet<String> announcedWords = new java.util.HashSet<>();
    private final Handler hudHandler = new Handler(Looper.getMainLooper());
    private final Runnable hudTick = new Runnable() {
        @Override
        public void run() {
            updateMultiplayerHud();
            hudHandler.postDelayed(this, 1000);
        }
    };

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeManager.getInstance().applyTheme(this);

        setContentView(R.layout.game);

        gameWrapper = findViewById(R.id.game_wrapper);
        toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.app_name);
        setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        toolbar.setNavigationOnClickListener(v -> navigateToHome());

        // Edge-to-edge (Android 15+): keep the toolbar below the status bar and the board above
        // the navigation bar.
        WindowInsetsHelper.padTop(toolbar);
        WindowInsetsHelper.padBoard(gameWrapper);

        if (savedInstanceState != null) {
            try {
                restoreGame(savedInstanceState);
            } catch (Exception e) {
                // On API < 11, the above should work fine because onSaveInstanceState should be
                // called before onPause. However, on API >= 11, onPause is always called _before_
                // onSaveInstanceState. In these cases, we will have to resort to the preferences
                // in order to restore our game (http://stackoverflow.com/a/28549669).
                Log.e(TAG, "error restoring state from savedInstanceState, trying to look for saved game in preferences", e);
                if (hasSavedGame()) {
                    if (!restoreGame()) {
                        finish();
                        return;
                    }
                }
            }
            return;
        }
        try {
            String action = getIntent().getAction();
            switch (action) {
                case "com.relexica.action.RESTORE_GAME":
                    if (!restoreGame()) {
                        finish();
                        return;
                    }
                    break;

                case "com.relexica.action.NEW_GAME":
                    GameMode gameMode = getIntent().getExtras().getParcelable("gameMode");
                    String[] board = getIntent().getExtras().getStringArray("board");

                    String langName = getIntent().getExtras().getString("lang");
                    Language language = Language.from(langName);

                    game = board != null
                        ? new Game(this, gameMode, language, board)
                        : Game.generateGame(this, gameMode, language);

                    multiplayer = getIntent().getBooleanExtra("multiplayer", false);
                    matchStartAt = getIntent().getLongExtra("matchStartAt", 0);

                    setupGameView(game);
                    break;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error creating new Lexica game. Will finish() the GameActivity in the hope it gracefully returns to the main menu.", e);
            finish();
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.game_menu, toolbar.getMenu());
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case R.id.rotate:
                game.rotateBoard();
                break;
            case R.id.end_game:
                promptToEndGame();
                break;
        }
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        return game.getStatus() != Game.GameStatus.GAME_FINISHED;
    }

    private void promptToEndGame() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_end_game_confirm_title)
                .setMessage(R.string.dialog_end_game_confirm_message)
                .setPositiveButton(R.string.menu_end_game, (dialog, which) -> game.endNow())
                .setNegativeButton(R.string.button_cancel, null)
                .show();
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    private boolean restoreGame() {
        try {
            clearSavedGame();
            game = new Game(this, new GameSaverPersistent(this));
            setupGameView(game);
            return true;
        } catch (Exception e) {
            // Be forgiving here, because although it only happens infrequently, we need the flexibility
            // to be able to change the format that game saves have on disk. Given Lexica is a very
            // casual game, so it hopefully isn't the end of the world to throw away games infrequently
            // upon updating Lexica.
            Log.e(TAG, "Error restoring game.", e);
            return false;
        }
    }

    private void restoreGame(Bundle bun) {
        game = new Game(this, new GameSaverTransient(bun));
        setupGameView(game);
    }

    private void setupGameView(Game game) {
        LexicaView lv = new LexicaView(this, game);

        if (synch != null) {
            synch.abort();
        }

        synch = new Synchronizer();
        synch.setCounter(game);
        synch.addEvent(lv);
        synch.setFinalizer(this);

        ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        lv.setKeepScreenOn(true);
        lv.setFocusableInTouchMode(true);

        gameWrapper.removeAllViews();
        gameWrapper.addView(lv, lp);

        if (multiplayer) {
            androidx.compose.ui.platform.ComposeView raceHud = new androidx.compose.ui.platform.ComposeView(this);
            com.relexica.ui.RaceHudKt.installRaceHud(raceHud);
            FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hp.gravity = Gravity.TOP;
            gameWrapper.addView(raceHud, hp);
        }
    }

    /**
     * Broadcast our running score each tick. The race scoreboard (a ComposeView)
     * renders everyone's scores live from MatchManager, so nothing to draw here.
     */
    private void updateMultiplayerHud() {
        if (!multiplayer || game == null || game.getStatus() != Game.GameStatus.GAME_RUNNING) {
            return;
        }
        MatchManager.INSTANCE.sendScore(game.getScore());
        MatchManager.INSTANCE.setSecondsRemaining((int) Math.ceil(game.getTimeRemainingInMillis() / 1000.0));
        // Announce newly found long words (≥6 letters); skip invalid ("+") entries.
        java.util.ListIterator<String> it = game.listIterator();
        while (it.hasNext()) {
            String w = it.next();
            if (w.startsWith("+")) {
                continue;
            }
            if (announcedWords.add(w) && w.length() >= 6) {
                MatchManager.INSTANCE.sendWord(w);
            }
        }
    }

    /** Hold the game until the shared start time, counting 3·2·1 so both begin together. */
    private void beginCountdown() {
        if (countingDown) {
            return;
        }
        countingDown = true;
        if (countdownOverlay == null) {
            countdownOverlay = new TextView(this);
            countdownOverlay.setGravity(Gravity.CENTER);
            countdownOverlay.setTextColor(0xFFFFFFFF);
            countdownOverlay.setTextSize(80f);
            countdownOverlay.setBackgroundColor(0xCC000000);
            gameWrapper.addView(countdownOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        countdownTick();
    }

    private void countdownTick() {
        long remaining = matchStartAt - System.currentTimeMillis();
        if (remaining <= 0) {
            if (countdownOverlay != null) {
                gameWrapper.removeView(countdownOverlay);
                countdownOverlay = null;
            }
            countingDown = false;
            if (game.getStatus() == Game.GameStatus.GAME_STARTING) {
                game.start();
                synch.start();
            }
            return;
        }
        int secs = (int) Math.ceil(remaining / 1000.0);
        countdownOverlay.setText(String.valueOf(secs));
        hudHandler.postDelayed(this::countdownTick, 150);
    }

    private void saveGamePersistent() {
        if (game.getStatus() == Game.GameStatus.GAME_RUNNING) {
            game.pause();
            game.save(new GameSaverPersistent(this));
        }
    }

    private void saveGameTransient(Bundle state) {
        if (game.getStatus() == Game.GameStatus.GAME_RUNNING) {
            game.pause();
            game.save(new GameSaverTransient(state));
        }
    }

    private void navigateToHome() {
        synch.abort();
        saveGamePersistent();
        NavUtils.navigateUpFromSameTask(this);
    }

    public void onPause() {
        super.onPause();
        hudHandler.removeCallbacksAndMessages(null);
        countingDown = false;
        synch.abort();
        saveGamePersistent();
    }

    public void onResume() {
        super.onResume();
        if (multiplayer) {
            hudHandler.removeCallbacks(hudTick);
            hudHandler.post(hudTick);
        }
        if (game == null) {
            Toast.makeText(this, R.string.error_restoring_game, Toast.LENGTH_SHORT).show();;
            NavUtils.navigateUpFromSameTask(this);
            return;
        }

        switch (game.getStatus()) {
            case GAME_STARTING:
                if (multiplayer && matchStartAt > System.currentTimeMillis() + 250) {
                    beginCountdown();
                } else {
                    game.start();
                    synch.start();
                }
                break;
            case GAME_PAUSED:
                game.unpause();
                synch.start();
                break;
            case GAME_FINISHED:
                finishGame();
                break;
        }
    }

    public void doFinalEvent() {
        finishGame();
    }

    private boolean hasSavedGame() {
        return new GameSaverPersistent(this).hasSavedGame();
    }

    private void clearSavedGame() {
        new GameSaverPersistent(this).clearSavedGame();
    }

    private void finishGame() {
        synch.abort();
        clearSavedGame();

        Database.writeExecutor.execute(() -> {
            ResultRepository repo = new ResultRepository(this);
            repo.recordGameResult(game);
        });

        if (multiplayer) {
            MatchManager.INSTANCE.sendResult(game.getScore());
            startActivity(new Intent(this, MatchResultActivity.class));
            finish();
            return;
        }

        Intent scoreIntent = createScoreIntent();
        startActivity(scoreIntent);
        finish();
    }

    public void showFoundWords() {
        synch.abort();
        saveGamePersistent();

        Intent scoreIntent = createScoreIntent();
        scoreIntent.putExtra(ScoreActivity.ONLY_FOUND_WORDS, true);
        startActivity(scoreIntent);
    }

    private Intent createScoreIntent() {
        final Bundle bundleWithSavedGame = new Bundle();
        game.save(new GameSaverTransient(bundleWithSavedGame));

        Intent scoreIntent = new Intent("com.relexica.action.SCORE");
        scoreIntent.putExtras(bundleWithSavedGame);
        return scoreIntent;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        saveGameTransient(outState);
    }

}
