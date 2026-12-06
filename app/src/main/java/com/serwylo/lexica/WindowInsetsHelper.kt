package com.serwylo.lexica

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * On Android 15+ (targetSdk 35) edge-to-edge is enforced, so content draws behind the system
 * bars. The Compose screens handle this via window insets; these helpers do the same for the
 * remaining XML (View-based) screens — pad a top bar by the status-bar inset so its content sits
 * below the status bar (its background still fills behind it), and pad a bottom bar/content by the
 * navigation-bar inset.
 */
object WindowInsetsHelper {

    @JvmStatic
    fun padTop(view: View) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(top = bars.top)
            insets
        }
    }

    @JvmStatic
    fun padBottom(view: View) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(bottom = bars.bottom)
            insets
        }
    }

    /**
     * For the game board: keep it clear of the left/right system-gesture zones (the back-gesture
     * strips in gesture navigation) so dragging across edge-column tiles isn't hijacked as a back
     * swipe — a long-standing problem on edge-to-edge devices. Adaptive: the gesture insets are
     * zero with 3-button navigation, so the board stays full-width there.
     */
    @JvmStatic
    fun padBoard(view: View) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val gestures = insets.getInsets(WindowInsetsCompat.Type.systemGestures())
            v.updatePadding(
                left = gestures.left,
                right = gestures.right,
                bottom = maxOf(bars.bottom, gestures.bottom),
            )
            insets
        }
    }
}
