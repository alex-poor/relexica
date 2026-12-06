package com.serwylo.lexica.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Forkable brand palette (see ~/projects/forkable/brand/tokens.css)
val FkNavy = Color(0xFF14213D)       // ink
val FkOrange = Color(0xFFF26B1D)     // company accent
val FkBlue = Color(0xFF1F6FD6)       // commons accent

// Light neutrals
val FkPaper = Color(0xFFF5F7FA)
val FkSurface = Color(0xFFFFFFFF)
val FkMuted = Color(0xFF5A6478)
val FkLine = Color(0xFFDDE2EC)
val FkCompanySoft = Color(0xFFFDEADD)
val FkCommonsSoft = Color(0xFFE4EEFB)

// Dark neutrals / brightened accents
val FkInkDark = Color(0xFFE8ECF5)
val FkOrangeDark = Color(0xFFFF8A46)
val FkBlueDark = Color(0xFF5C9BF0)
val FkPaperDark = Color(0xFF0D1322)
val FkSurfaceDark = Color(0xFF141B2D)
val FkMutedDark = Color(0xFF9AA4BD)
val FkLineDark = Color(0xFF273044)
val FkCompanySoftDark = Color(0xFF2A1B12)
val FkCommonsSoftDark = Color(0xFF141F33)

val RelexicaLightColors = lightColorScheme(
    primary = FkOrange,
    onPrimary = Color.White,
    primaryContainer = FkCompanySoft,
    onPrimaryContainer = FkNavy,
    secondary = FkBlue,
    onSecondary = Color.White,
    secondaryContainer = FkCommonsSoft,
    onSecondaryContainer = FkNavy,
    background = FkPaper,
    onBackground = FkNavy,
    surface = FkSurface,
    onSurface = FkNavy,
    surfaceVariant = FkPaper,
    onSurfaceVariant = FkMuted,
    outline = FkLine,
)

val RelexicaDarkColors = darkColorScheme(
    primary = FkOrangeDark,
    onPrimary = FkNavy,
    primaryContainer = FkCompanySoftDark,
    onPrimaryContainer = FkInkDark,
    secondary = FkBlueDark,
    onSecondary = FkNavy,
    secondaryContainer = FkCommonsSoftDark,
    onSecondaryContainer = FkInkDark,
    background = FkPaperDark,
    onBackground = FkInkDark,
    surface = FkSurfaceDark,
    onSurface = FkInkDark,
    surfaceVariant = FkSurfaceDark,
    onSurfaceVariant = FkMutedDark,
    outline = FkLineDark,
)
