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
}
