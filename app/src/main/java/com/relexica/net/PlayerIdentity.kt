package com.relexica.net

import android.content.Context
import androidx.preference.PreferenceManager
import java.util.Locale

/** This player's display name, used in multiplayer. Cosmetic; stored in prefs. */
object PlayerIdentity {

    private const val KEY = "multiplayer_player_name"

    fun name(context: Context): String =
        PreferenceManager.getDefaultSharedPreferences(context).getString(KEY, "").orEmpty()

    fun setName(context: Context, name: String) {
        PreferenceManager.getDefaultSharedPreferences(context)
            .edit()
            .putString(KEY, name.trim().take(24))
            .apply()
    }

    /**
     * The player's region as an ISO 3166-1 alpha-2 code (e.g. "NZ"), imputed from
     * the current locale — not location services. Empty if the locale has no
     * region (e.g. a language-only locale).
     */
    fun region(): String = Locale.getDefault().country.uppercase()

    /** The flag emoji for a 2-letter country code, or "" if it isn't a valid one. */
    fun flagEmoji(cc: String): String {
        if (cc.length != 2 || cc.any { it !in 'A'..'Z' && it !in 'a'..'z' }) return ""
        val up = cc.uppercase()
        val base = 0x1F1E6 // regional indicator "A"
        val a = base + (up[0].code - 'A'.code)
        val b = base + (up[1].code - 'A'.code)
        return String(Character.toChars(a)) + String(Character.toChars(b))
    }
}
