package com.serwylo.lexica.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.preference.PreferenceManager

/**
 * Follows the same in-app "theme" preference the XML screens use (via ThemeManager),
 * so the Compose screens (home, choosers) stay consistent with the rest of the app.
 * "high_contrast" maps to the light Compose scheme (high contrast is an XML-only theme).
 */
@Composable
fun RelexicaTheme(
    darkTheme: Boolean = isAppDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) RelexicaDarkColors else RelexicaLightColors,
        typography = RelexicaTypography,
        content = content,
    )
}

@Composable
private fun isAppDarkTheme(): Boolean {
    val context = LocalContext.current
    return remember {
        val pref = PreferenceManager.getDefaultSharedPreferences(context)
            .getString("theme", "light")
        pref == "dark"
    }
}
