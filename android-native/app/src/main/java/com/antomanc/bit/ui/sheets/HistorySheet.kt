package com.antomanc.bit.ui.sheets

import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.antomanc.bit.data.HistoryEntry
import com.antomanc.bit.data.SaveSource
import com.antomanc.bit.data.WeightUnit
import com.antomanc.bit.ui.LocalStrings
import com.antomanc.bit.ui.components.BitIcons
import com.antomanc.bit.ui.formatWeight
import com.antomanc.bit.ui.theme.DataMono
import com.antomanc.bit.ui.theme.bitPalette

@Composable
fun HistorySheet(
    history: List<HistoryEntry>,
    recent: List<Int>,
    unit: WeightUnit,
    onDelete: (Long) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    var confirmClear by remember { mutableStateOf(false) }

    BitSheet(onDismiss = onDismiss) {
        SheetHeader(title = strings.historyTitle) {
            if (history.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) {
                    Text(strings.clear, color = scheme.onSurfaceVariant)
                }
            }
        }

        if (recent.size >= 4) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = strings.linked.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatWeight(recent.last(), unit),
                        style = DataMono,
                        color = MaterialTheme.bitPalette.signal,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(8.dp))
                LiveTrace(values = recent, modifier = Modifier.fillMaxWidth().height(48.dp))
            }
        }

        if (history.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(scheme.surfaceContainerHigh, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = BitIcons.Clock,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = strings.historyEmpty,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = strings.historyEmptyBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .padding(top = 4.dp),
            ) {
                items(history, key = { it.id }) { entry ->
                    HistoryRow(
                        entry = entry,
                        unit = unit,
                        onDelete = { onDelete(entry.id) },
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(strings.clearConfirm) },
            text = { Text(strings.clearConfirmCount(history.size)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClear()
                    },
                ) { Text(strings.clear, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(strings.cancel) }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    unit: WeightUnit,
    onDelete: () -> Unit,
) {
    val strings = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val palette = MaterialTheme.bitPalette
    val sourceLabel = when (entry.source) {
        SaveSource.Auto -> strings.sourceAuto
        SaveSource.Manual -> strings.sourceManual
        SaveSource.DoubleClick -> strings.sourceDoubleClick
        SaveSource.SaveAndTare -> strings.sourceSaveAndTare
    }
    val sourceColor = when (entry.source) {
        SaveSource.Auto -> palette.signal
        SaveSource.Manual -> scheme.onSurfaceVariant
        SaveSource.DoubleClick -> palette.tare
        SaveSource.SaveAndTare -> palette.tare
    }
    val relative = DateUtils.getRelativeTimeSpanString(
        entry.timestamp,
        System.currentTimeMillis(),
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formatWeight(entry.grams, unit),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (entry.grams < 0) palette.tare else scheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = sourceLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = sourceColor,
                )
                Text(
                    text = "  ·  $relative",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = strings.cancel,
                tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun LiveTrace(values: List<Int>, modifier: Modifier = Modifier) {
    val palette = MaterialTheme.bitPalette
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    if (values.size < 2) return
    Canvas(modifier = modifier) {
        val minV = values.min()
        val maxV = values.max()
        val span = (maxV - minV).coerceAtLeast(1)
        val pad = 4.dp.toPx()
        val usable = size.height - pad * 2f
        val stepX = (size.width - pad * 2f) / (values.size - 1)

        fun pointAt(index: Int): Offset {
            val v = values[index]
            val x = pad + stepX * index
            val y = pad + usable - (v - minV).toFloat() / span * usable
            return Offset(x, y)
        }

        val path = Path()
        for (i in values.indices) {
            val p = pointAt(i)
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        // Soft area under the trace
        val area = Path().apply {
            addPath(path)
            lineTo(pad + stepX * (values.size - 1), size.height - pad)
            lineTo(pad, size.height - pad)
            close()
        }
        drawPath(
            path = area,
            brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                colors = listOf(palette.signal.copy(alpha = 0.18f), palette.signal.copy(alpha = 0f)),
            ),
        )
        drawPath(
            path = path,
            color = palette.signal,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val last = pointAt(values.lastIndex)
        drawCircle(color = surface, radius = 5.5.dp.toPx(), center = last)
        drawCircle(color = palette.signal, radius = 3.5.dp.toPx(), center = last)
    }
}
