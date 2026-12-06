package com.serwylo.lexica.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.serwylo.lexica.R

@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: Int) = Font(
    R.font.figtree,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

// Figtree variable font (brand face). Weights apply on API 26+; older devices
// fall back to the base instance, which is acceptable.
val Figtree = FontFamily(
    figtree(400),
    figtree(500),
    figtree(600),
    figtree(700),
    figtree(800),
)

val RelexicaTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Figtree, fontWeight = FontWeight(800)),
        displayMedium = displayMedium.copy(fontFamily = Figtree, fontWeight = FontWeight(800)),
        displaySmall = displaySmall.copy(fontFamily = Figtree, fontWeight = FontWeight(800)),
        headlineLarge = headlineLarge.copy(fontFamily = Figtree, fontWeight = FontWeight(800)),
        headlineMedium = headlineMedium.copy(fontFamily = Figtree, fontWeight = FontWeight(700)),
        headlineSmall = headlineSmall.copy(fontFamily = Figtree, fontWeight = FontWeight(700)),
        titleLarge = titleLarge.copy(fontFamily = Figtree, fontWeight = FontWeight(700)),
        titleMedium = titleMedium.copy(fontFamily = Figtree, fontWeight = FontWeight(600)),
        titleSmall = titleSmall.copy(fontFamily = Figtree, fontWeight = FontWeight(600)),
        bodyLarge = bodyLarge.copy(fontFamily = Figtree, fontWeight = FontWeight(400)),
        bodyMedium = bodyMedium.copy(fontFamily = Figtree, fontWeight = FontWeight(400)),
        bodySmall = bodySmall.copy(fontFamily = Figtree, fontWeight = FontWeight(400)),
        labelLarge = labelLarge.copy(fontFamily = Figtree, fontWeight = FontWeight(600)),
        labelMedium = labelMedium.copy(fontFamily = Figtree, fontWeight = FontWeight(600)),
        labelSmall = labelSmall.copy(fontFamily = Figtree, fontWeight = FontWeight(600)),
    )
}

// Eyebrow / label style: uppercase, letter-spaced, per brand type.md
val EyebrowStyle = TextStyle(
    fontFamily = Figtree,
    fontWeight = FontWeight(600),
    fontSize = 13.sp,
    letterSpacing = 2.sp,
)
