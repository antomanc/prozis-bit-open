package com.antomanc.bit.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.antomanc.bit.data.ThemeChoice

/**
 * Colours the Material scheme does not model: the measurement signal itself.
 *
 * `signal` is reserved for live weight. Nothing else in the app uses it, which
 * is what makes the readout feel like an instrument rather than a dashboard.
 */
@Immutable
data class BitPalette(
    val signal: Color,
    val signalMuted: Color,
    val tare: Color,
    val warning: Color,
    val track: Color,
    val hairline: Color,
)

private val SagePaletteLight = BitPalette(
    signal = Color(0xFF1F5C4A),
    signalMuted = Color(0xFF9CC4B0),
    tare = Color(0xFF9A5B2C),
    warning = Color(0xFFA94A28),
    track = Color(0xFFDCE2DA),
    hairline = Color(0xFFE0E0D7),
)

private val SagePaletteDark = BitPalette(
    signal = Color(0xFF8DD3B5),
    signalMuted = Color(0xFF3F6E5A),
    tare = Color(0xFFF2B68C),
    warning = Color(0xFFFFB4A1),
    track = Color(0xFF262B28),
    hairline = Color(0xFF2A302C),
)

private val CopperPaletteLight = BitPalette(
    signal = Color(0xFF9C4A22),
    signalMuted = Color(0xFFD9A489),
    tare = Color(0xFF6C5D2F),
    warning = Color(0xFFA63018),
    track = Color(0xFFEADCD2),
    hairline = Color(0xFFE8DAD0),
)

private val CopperPaletteDark = BitPalette(
    signal = Color(0xFFFFB693),
    signalMuted = Color(0xFF7C4A32),
    tare = Color(0xFFD8C58D),
    warning = Color(0xFFFFB4A1),
    track = Color(0xFF2C2521),
    hairline = Color(0xFF302823),
)

private val MonoPaletteLight = BitPalette(
    signal = Color(0xFF0E1113),
    signalMuted = Color(0xFFB4BABE),
    tare = Color(0xFF0068D6),
    warning = Color(0xFFC4161C),
    track = Color(0xFFE7E9EB),
    hairline = Color(0xFFE2E4E6),
)

private val MonoPaletteDark = BitPalette(
    signal = Color(0xFFF2F4F5),
    signalMuted = Color(0xFF5A6064),
    tare = Color(0xFF7FB6FF),
    warning = Color(0xFFFFB3AD),
    track = Color(0xFF1D2224),
    hairline = Color(0xFF23282A),
)

val LocalBitPalette = staticCompositionLocalOf { SagePaletteLight }

private fun bitPaletteFor(choice: ThemeChoice, dark: Boolean): BitPalette = when (choice) {
    ThemeChoice.Sage -> if (dark) SagePaletteDark else SagePaletteLight
    ThemeChoice.Copper -> if (dark) CopperPaletteDark else CopperPaletteLight
    ThemeChoice.Mono -> if (dark) MonoPaletteDark else MonoPaletteLight
}

@Composable
fun BitTheme(
    themeChoice: ThemeChoice = ThemeChoice.Sage,
    dynamicColor: Boolean = false,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scheme: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> colorSchemeFor(themeChoice, darkTheme)
    }
    // Dynamic colour is opt-in for people who want it, but the signal colour must
    // stay legible against a wallpaper-derived surface, so it falls back to the
    // scheme's primary instead of the hand-tuned palette.
    val palette = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        bitPaletteFor(ThemeChoice.Mono, darkTheme).copy(
            signal = scheme.onSurface,
            signalMuted = scheme.outline,
            track = scheme.surfaceContainerHighest,
            hairline = scheme.outlineVariant,
        )
    } else {
        bitPaletteFor(themeChoice, darkTheme)
    }

    CompositionLocalProvider(LocalBitPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = BitTypography,
            content = content,
        )
    }
}

val MaterialTheme.bitPalette: BitPalette
    @Composable get() = LocalBitPalette.current
