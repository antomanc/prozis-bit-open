package com.antomanc.bit.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.antomanc.bit.data.ThemeChoice

/**
 * Three deliberate palettes rather than one generic scheme.
 *
 * Every palette is derived from the object the app talks to: a milled aluminium
 * pocket instrument with a small LCD. Warm paper, machined metal, and a single
 * saturated accent that is used *only* for live measurement.
 */

// ---------------------------------------------------------------------------
// Sage — warm paper + deep pine. The default: quiet, organic, instrument-grade.
// ---------------------------------------------------------------------------

private val SageLight = lightColorScheme(
    primary = Color(0xFF1F5C4A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC6E6D6),
    onPrimaryContainer = Color(0xFF04271D),
    secondary = Color(0xFF4F6357),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD8E6DC),
    onSecondaryContainer = Color(0xFF10231A),
    tertiary = Color(0xFF9A5B2C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC4),
    onTertiaryContainer = Color(0xFF331200),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFF4F2EC),
    onBackground = Color(0xFF1A1C19),
    surface = Color(0xFFF4F2EC),
    onSurface = Color(0xFF1A1C19),
    surfaceVariant = Color(0xFFDEE4DC),
    onSurfaceVariant = Color(0xFF434842),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F5EF),
    surfaceContainer = Color(0xFFEFEEE7),
    surfaceContainerHigh = Color(0xFFE9E8E1),
    surfaceContainerHighest = Color(0xFFE3E2DB),
    outline = Color(0xFF73796F),
    outlineVariant = Color(0xFFC3C9C1),
    inverseSurface = Color(0xFF2F312E),
    inverseOnSurface = Color(0xFFF1F1EA),
    inversePrimary = Color(0xFF8DD3B5),
    scrim = Color(0xFF000000),
)

private val SageDark = darkColorScheme(
    primary = Color(0xFF8DD3B5),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF0E4C3C),
    onPrimaryContainer = Color(0xFFC6E6D6),
    secondary = Color(0xFFB6CCBD),
    onSecondary = Color(0xFF223529),
    secondaryContainer = Color(0xFF384B3F),
    onSecondaryContainer = Color(0xFFD8E6DC),
    tertiary = Color(0xFFF2B68C),
    onTertiary = Color(0xFF522300),
    tertiaryContainer = Color(0xFF73360E),
    onTertiaryContainer = Color(0xFFFFDCC4),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF0E1210),
    onBackground = Color(0xFFE2E3DD),
    surface = Color(0xFF0E1210),
    onSurface = Color(0xFFE2E3DD),
    surfaceVariant = Color(0xFF414743),
    onSurfaceVariant = Color(0xFFC1C8C1),
    surfaceContainerLowest = Color(0xFF090D0B),
    surfaceContainerLow = Color(0xFF161A17),
    surfaceContainer = Color(0xFF1A1F1C),
    surfaceContainerHigh = Color(0xFF252A26),
    surfaceContainerHighest = Color(0xFF303531),
    outline = Color(0xFF8B928C),
    outlineVariant = Color(0xFF414743),
    inverseSurface = Color(0xFFE2E3DD),
    inverseOnSurface = Color(0xFF1A1C19),
    inversePrimary = Color(0xFF1F5C4A),
    scrim = Color(0xFF000000),
)

// ---------------------------------------------------------------------------
// Copper — oxidised metal, burnt sienna, deep espresso ink.
// ---------------------------------------------------------------------------

private val CopperLight = lightColorScheme(
    primary = Color(0xFF9C4A22),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBCA),
    onPrimaryContainer = Color(0xFF351000),
    secondary = Color(0xFF77574A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFCDBCB),
    onSecondaryContainer = Color(0xFF2B160D),
    tertiary = Color(0xFF6C5D2F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF5E1A7),
    onTertiaryContainer = Color(0xFF231B00),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFF8F2EC),
    onBackground = Color(0xFF211A16),
    surface = Color(0xFFF8F2EC),
    onSurface = Color(0xFF211A16),
    surfaceVariant = Color(0xFFEFE0D7),
    onSurfaceVariant = Color(0xFF52443C),
    surfaceContainerLowest = Color(0xFFFFFBF7),
    surfaceContainerLow = Color(0xFFFBF5EF),
    surfaceContainer = Color(0xFFF5EFE9),
    surfaceContainerHigh = Color(0xFFEFE9E3),
    surfaceContainerHighest = Color(0xFFE9E3DD),
    outline = Color(0xFF85736A),
    outlineVariant = Color(0xFFD8C2B8),
    inverseSurface = Color(0xFF362F2B),
    inverseOnSurface = Color(0xFFFBEEE8),
    inversePrimary = Color(0xFFFFB693),
    scrim = Color(0xFF000000),
)

private val CopperDark = darkColorScheme(
    primary = Color(0xFFFFB693),
    onPrimary = Color(0xFF5A1C00),
    primaryContainer = Color(0xFF7C3411),
    onPrimaryContainer = Color(0xFFFFDBCA),
    secondary = Color(0xFFE7BEAE),
    onSecondary = Color(0xFF442A20),
    secondaryContainer = Color(0xFF5D4034),
    onSecondaryContainer = Color(0xFFFCDBCB),
    tertiary = Color(0xFFD8C58D),
    onTertiary = Color(0xFF3B2F05),
    tertiaryContainer = Color(0xFF534619),
    onTertiaryContainer = Color(0xFFF5E1A7),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF16110E),
    onBackground = Color(0xFFEDE0D9),
    surface = Color(0xFF16110E),
    onSurface = Color(0xFFEDE0D9),
    surfaceVariant = Color(0xFF52443C),
    onSurfaceVariant = Color(0xFFD8C2B8),
    surfaceContainerLowest = Color(0xFF100C09),
    surfaceContainerLow = Color(0xFF1E1815),
    surfaceContainer = Color(0xFF231C18),
    surfaceContainerHigh = Color(0xFF2E2622),
    surfaceContainerHighest = Color(0xFF39312C),
    outline = Color(0xFFA08D84),
    outlineVariant = Color(0xFF52443C),
    inverseSurface = Color(0xFFEDE0D9),
    inverseOnSurface = Color(0xFF211A16),
    inversePrimary = Color(0xFF9C4A22),
    scrim = Color(0xFF000000),
)

// ---------------------------------------------------------------------------
// Mono — laboratory white/black, zero chroma, one electric signal colour.
// ---------------------------------------------------------------------------

private val MonoLight = lightColorScheme(
    primary = Color(0xFF101214),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE3E6E8),
    onPrimaryContainer = Color(0xFF0A0C0D),
    secondary = Color(0xFF4C5155),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3E6E8),
    onSecondaryContainer = Color(0xFF16191B),
    tertiary = Color(0xFF0068D6),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD6E5FF),
    onTertiaryContainer = Color(0xFF001B3D),
    error = Color(0xFFC4161C),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD7),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF0E1113),
    surface = Color(0xFFFAFAFA),
    onSurface = Color(0xFF0E1113),
    surfaceVariant = Color(0xFFE6E8EA),
    onSurfaceVariant = Color(0xFF484C4F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F5F6),
    surfaceContainer = Color(0xFFEEEFF1),
    surfaceContainerHigh = Color(0xFFE8EAEC),
    surfaceContainerHighest = Color(0xFFE2E4E6),
    outline = Color(0xFF787D80),
    outlineVariant = Color(0xFFC6CACD),
    inverseSurface = Color(0xFF2C3033),
    inverseOnSurface = Color(0xFFF1F2F3),
    inversePrimary = Color(0xFFC3C8CC),
    scrim = Color(0xFF000000),
)

private val MonoDark = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF0A0C0D),
    primaryContainer = Color(0xFF2A2E31),
    onPrimaryContainer = Color(0xFFF1F2F3),
    secondary = Color(0xFFBCC1C4),
    onSecondary = Color(0xFF23272A),
    secondaryContainer = Color(0xFF3A3F42),
    onSecondaryContainer = Color(0xFFE3E6E8),
    tertiary = Color(0xFF7FB6FF),
    onTertiary = Color(0xFF002F63),
    tertiaryContainer = Color(0xFF00468F),
    onTertiaryContainer = Color(0xFFD6E5FF),
    error = Color(0xFFFFB3AD),
    onError = Color(0xFF68000A),
    errorContainer = Color(0xFF93000F),
    onErrorContainer = Color(0xFFFFDAD7),
    background = Color(0xFF07090A),
    onBackground = Color(0xFFE6E8EA),
    surface = Color(0xFF07090A),
    onSurface = Color(0xFFE6E8EA),
    surfaceVariant = Color(0xFF44484B),
    onSurfaceVariant = Color(0xFFC6CACD),
    surfaceContainerLowest = Color(0xFF040607),
    surfaceContainerLow = Color(0xFF111416),
    surfaceContainer = Color(0xFF161A1C),
    surfaceContainerHigh = Color(0xFF202527),
    surfaceContainerHighest = Color(0xFF2A2F32),
    outline = Color(0xFF8D9295),
    outlineVariant = Color(0xFF44484B),
    inverseSurface = Color(0xFFE6E8EA),
    inverseOnSurface = Color(0xFF0E1113),
    inversePrimary = Color(0xFF101214),
    scrim = Color(0xFF000000),
)

fun colorSchemeFor(choice: ThemeChoice, dark: Boolean): ColorScheme = when (choice) {
    ThemeChoice.Sage -> if (dark) SageDark else SageLight
    ThemeChoice.Copper -> if (dark) CopperDark else CopperLight
    ThemeChoice.Mono -> if (dark) MonoDark else MonoLight
}

fun ThemeChoice.label(): String = when (this) {
    ThemeChoice.Sage -> "Sage"
    ThemeChoice.Copper -> "Copper"
    ThemeChoice.Mono -> "Mono"
}
