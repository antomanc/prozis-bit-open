package com.antomanc.bit.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Hand-drawn line icons for the handful of concepts Material's core set does not
 * ship. Stroke-based on a 24-unit grid, 2-unit stroke, round caps — matching the
 * clamp feel of the core rounded icons next to them.
 */
object BitIcons {
    private val ink = SolidColor(Color.Black)

    private fun ImageVector.Builder.stroke(
        strokeWidth: Float = 2f,
        block: PathBuilder.() -> Unit,
    ) {
        path(
            stroke = ink,
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy)
        arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = r * 2, dy1 = 0f)
        arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = -r * 2, dy1 = 0f)
        close()
    }

    val Clock: ImageVector by lazy {
        ImageVector.Builder(
            name = "BitClock",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            stroke { circle(12f, 12f, 8.6f) }
            stroke {
                moveTo(12f, 7.2f)
                verticalLineTo(12.2f)
                lineTo(15.6f, 14.4f)
            }
        }.build()
    }

    val Bookmark: ImageVector by lazy {
        ImageVector.Builder(
            name = "BitBookmark",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            stroke {
                moveTo(6.5f, 4f)
                horizontalLineTo(17.5f)
                verticalLineTo(20f)
                lineTo(12f, 16.2f)
                lineTo(6.5f, 20f)
                close()
            }
        }.build()
    }

    val Sliders: ImageVector by lazy {
        ImageVector.Builder(
            name = "BitSliders",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            stroke {
                moveTo(3.5f, 7f)
                horizontalLineTo(20.5f)
                moveTo(3.5f, 12f)
                horizontalLineTo(20.5f)
                moveTo(3.5f, 17f)
                horizontalLineTo(20.5f)
            }
            stroke { circle(9f, 7f, 2.1f) }
            stroke { circle(15.5f, 12f, 2.1f) }
            stroke { circle(7.5f, 17f, 2.1f) }
        }.build()
    }

    val Pulse: ImageVector by lazy {
        ImageVector.Builder(
            name = "BitPulse",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            stroke {
                moveTo(2.8f, 12.5f)
                horizontalLineTo(6.6f)
                lineTo(9f, 6.2f)
                lineTo(13.2f, 18f)
                lineTo(15.8f, 12.5f)
                horizontalLineTo(21.2f)
            }
        }.build()
    }

    val Power: ImageVector by lazy {
        ImageVector.Builder(
            name = "BitPower",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            stroke {
                moveTo(12f, 3.2f)
                verticalLineTo(11f)
            }
            stroke {
                moveTo(7.2f, 6f)
                arcToRelative(8f, 8f, 0f, isMoreThanHalf = false, isPositiveArc = false, dx1 = 9.6f, dy1 = 0f)
            }
        }.build()
    }

    val Copy: ImageVector by lazy {
        ImageVector.Builder(
            name = "BitCopy",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            stroke {
                moveTo(9f, 9f)
                horizontalLineTo(19f)
                verticalLineTo(19f)
                horizontalLineTo(9f)
                close()
            }
            stroke {
                moveTo(15f, 9f)
                verticalLineTo(5f)
                horizontalLineTo(5f)
                verticalLineTo(15f)
                horizontalLineTo(9f)
            }
        }.build()
    }
}
