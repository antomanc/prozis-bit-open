package com.antomanc.bit.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antomanc.bit.data.WeightUnit
import com.antomanc.bit.ui.LocalStrings
import com.antomanc.bit.ui.dialRange
import com.antomanc.bit.ui.unitLabel
import com.antomanc.bit.ui.weightNumber
import com.antomanc.bit.ui.theme.WeightReadout
import com.antomanc.bit.ui.theme.WeightUnitLabel
import com.antomanc.bit.ui.theme.bitPalette
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun WeightDial(
    grams: Int?,
    unit: WeightUnit,
    stable: Boolean,
    live: Boolean,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val palette = MaterialTheme.bitPalette
    val scheme = MaterialTheme.colorScheme

    val value = grams ?: 0
    val range = dialRange(value)
    val target = (abs(value).toFloat() / range).coerceIn(0f, 1f)
    val fraction by animateFloatAsState(
        targetValue = target,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "dialFraction",
    )
    val arcColor by animateColorAsState(
        targetValue = when {
            !live || grams == null -> palette.track
            value < 0 -> palette.tare
            stable -> palette.signal
            else -> palette.signalMuted
        },
        animationSpec = tween(320),
        label = "dialColor",
    )
    val tickColor = scheme.outlineVariant.copy(alpha = 0.55f)

    val number = grams?.let { weightNumber(it, unit) } ?: strings.waitingForScale
    val negative = grams != null && grams < 0
    val fontSize = when {
        number.length <= 3 -> 104.sp
        number.length == 4 -> 90.sp
        number.length == 5 -> 74.sp
        else -> 60.sp
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clearAndSetSemantics {},
        ) {
            val stroke = 9.dp.toPx()
            val radius = size.minDimension / 2f - stroke / 2f - 1.dp.toPx()
            val center = Offset(size.width / 2f, size.height / 2f)
            val arcSize = Size(radius * 2f, radius * 2f)
            val topLeft = Offset(center.x - radius, center.y - radius)

            // Track
            drawArc(
                color = palette.track.copy(alpha = if (live) 0.9f else 0.55f),
                startAngle = START_ANGLE,
                sweepAngle = SWEEP_ANGLE,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )

            // Tick ring, lit up to the current value
            val tickOuter = radius - stroke / 2f - 13.dp.toPx()
            val litCount = (fraction * TICKS).toInt()
            for (i in 0..TICKS) {
                val angle = Math.toRadians(START_ANGLE + SWEEP_ANGLE * i / TICKS.toDouble())
                val major = i % 5 == 0
                val length = if (major) 11.dp.toPx() else 5.dp.toPx()
                val inner = tickOuter - length
                val lit = i <= litCount && live && grams != null
                drawLine(
                    color = when {
                        lit -> arcColor.copy(alpha = 0.75f)
                        else -> tickColor
                    },
                    start = Offset(center.x + cos(angle).toFloat() * inner, center.y + sin(angle).toFloat() * inner),
                    end = Offset(center.x + cos(angle).toFloat() * tickOuter, center.y + sin(angle).toFloat() * tickOuter),
                    strokeWidth = if (major) 1.8.dp.toPx() else 1.1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Value arc
            val sweep = SWEEP_ANGLE * fraction
            if (sweep > 0.6f && live && grams != null) {
                drawArc(
                    color = arcColor,
                    startAngle = START_ANGLE,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )

                // Knob on the arc where the reading sits
                val angle = Math.toRadians((START_ANGLE + sweep).toDouble())
                val knob = Offset(
                    center.x + cos(angle).toFloat() * radius,
                    center.y + sin(angle).toFloat() * radius,
                )
                drawCircle(color = scheme.surface, radius = 8.5.dp.toPx(), center = knob)
                drawCircle(color = arcColor, radius = 5.5.dp.toPx(), center = knob)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 44.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = number,
                    style = WeightReadout.copy(
                        fontSize = fontSize,
                        lineHeight = (fontSize.value * 1.02f).sp,
                    ),
                    color = when {
                        !live || grams == null -> scheme.onSurface.copy(alpha = 0.32f)
                        negative -> palette.tare
                        else -> scheme.onSurface
                    },
                    maxLines = 1,
                    softWrap = false,
                )
                if (grams != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = unitLabel(unit),
                        style = WeightUnitLabel,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 14.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            StabilityPill(stable = stable, live = live)
        }
    }
}

@Composable
private fun StabilityPill(stable: Boolean, live: Boolean) {
    val strings = LocalStrings.current
    val palette = MaterialTheme.bitPalette
    val scheme = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "settle")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse",
    )

    val label = when {
        !live -> strings.statusIdle
        stable -> strings.stable
        else -> strings.settling
    }
    val dotColor = when {
        !live -> scheme.outline
        stable -> palette.signal
        else -> palette.signalMuted.copy(alpha = if (pulse < 0.7f) pulse else pulse)
    }
    val textColor = when {
        !live -> scheme.onSurfaceVariant.copy(alpha = 0.7f)
        stable -> palette.signal
        else -> scheme.onSurfaceVariant
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .background(
                color = if (stable && live) palette.signal.copy(alpha = 0.10f) else scheme.surfaceContainerHigh.copy(alpha = 0.9f),
                shape = CircleShape,
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Box(
            Modifier
                .size(7.dp)
                .background(dotColor, CircleShape),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
        )
    }
}

private const val START_ANGLE = 135f
private const val SWEEP_ANGLE = 270f
private const val TICKS = 60
