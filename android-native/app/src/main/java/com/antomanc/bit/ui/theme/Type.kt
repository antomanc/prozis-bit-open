package com.antomanc.bit.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.antomanc.bit.R

private fun manrope(weight: Int) = Font(
    resId = R.font.manrope,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Manrope = FontFamily(
    manrope(200),
    manrope(300),
    manrope(400),
    manrope(500),
    manrope(600),
    manrope(700),
    manrope(800),
)

private val Trimmed = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

private fun base(
    size: Int,
    lineHeight: Int,
    weight: FontWeight,
    tracking: Double = 0.0,
) = TextStyle(
    fontFamily = Manrope,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
    lineHeightStyle = Trimmed,
)

val BitTypography = Typography(
    displayLarge = base(57, 62, FontWeight.SemiBold, (-1.6)),
    displayMedium = base(45, 50, FontWeight.SemiBold, (-1.2)),
    displaySmall = base(36, 42, FontWeight.SemiBold, (-0.8)),
    headlineLarge = base(32, 38, FontWeight.SemiBold, (-0.7)),
    headlineMedium = base(28, 34, FontWeight.SemiBold, (-0.5)),
    headlineSmall = base(24, 30, FontWeight.SemiBold, (-0.3)),
    titleLarge = base(22, 28, FontWeight.SemiBold, (-0.3)),
    titleMedium = base(16, 22, FontWeight.SemiBold, 0.0),
    titleSmall = base(14, 20, FontWeight.SemiBold, 0.1),
    bodyLarge = base(16, 24, FontWeight.Normal, 0.1),
    bodyMedium = base(14, 21, FontWeight.Normal, 0.15),
    bodySmall = base(12, 17, FontWeight.Normal, 0.2),
    labelLarge = base(14, 20, FontWeight.SemiBold, 0.2),
    labelMedium = base(12, 16, FontWeight.SemiBold, 0.5),
    labelSmall = base(11, 15, FontWeight.Bold, 0.7),
)

/**
 * The hero readout. Deliberately its own style: very tight tracking, a weight
 * that reads as an engraved plate rather than a UI label.
 */
val WeightReadout = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight.Medium,
    fontSize = 104.sp,
    lineHeight = 104.sp,
    letterSpacing = (-6).sp,
)

val WeightUnitLabel = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight.SemiBold,
    fontSize = 22.sp,
    lineHeight = 24.sp,
    letterSpacing = 0.4.sp,
)

/** Monospaced-feeling tabular line used by diagnostics and history rows. */
val DataMono = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight.Medium,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.2.sp,
)
