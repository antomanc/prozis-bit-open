package com.antomanc.bit.ui

import com.antomanc.bit.data.WeightUnit
import java.util.Locale
import kotlin.math.abs

private const val GRAMS_PER_OUNCE = 28.349523125

/** Value only, no unit. Negative numbers use a true minus sign. */
fun weightNumber(grams: Int, unit: WeightUnit): String = when (unit) {
    WeightUnit.Grams -> grams.toString().replace('-', '\u2212')
    WeightUnit.Ounces -> {
        val oz = grams / GRAMS_PER_OUNCE
        val pattern = if (abs(oz) < 100) "%.2f" else "%.1f"
        String.format(Locale.getDefault(), pattern, oz).replace('-', '\u2212')
    }
}

fun unitLabel(unit: WeightUnit): String = when (unit) {
    WeightUnit.Grams -> "g"
    WeightUnit.Ounces -> "oz"
}

fun formatWeight(grams: Int, unit: WeightUnit): String = "${weightNumber(grams, unit)} ${unitLabel(unit)}"

/**
 * Auto-ranging full scale, like a bench meter.
 *
 * The arc never represents more than a comfortable fraction of its span, so the
 * needle keeps a steady visual sensitivity whether you are weighing 12 g or 4 kg.
 */
fun dialRange(grams: Int): Int {
    val target = (abs(grams) * 1.25f).coerceAtLeast(8f)
    val steps = intArrayOf(
        10, 20, 25, 50, 100, 200, 250, 500,
        1_000, 2_000, 2_500, 5_000, 10_000, 15_000, 20_000, 30_000,
    )
    return steps.firstOrNull { it >= target } ?: 30_000
}
