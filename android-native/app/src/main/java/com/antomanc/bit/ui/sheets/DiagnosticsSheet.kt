package com.antomanc.bit.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.antomanc.bit.data.ScaleSnapshot
import com.antomanc.bit.ui.LocalStrings
import com.antomanc.bit.ui.components.BitIcons
import com.antomanc.bit.ui.theme.DataMono
import com.antomanc.bit.ui.theme.bitPalette
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsSheet(
    snapshot: ScaleSnapshot,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val palette = MaterialTheme.bitPalette
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val hasData = snapshot.firmwareVersion != null || snapshot.rawCounts != null

    BitSheet(onDismiss = onDismiss) {
        SheetHeader(title = strings.diagnosticsTitle) {
            if (hasData) {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(buildReport(snapshot)))
                        copied = true
                    },
                ) {
                    Icon(
                        imageVector = BitIcons.Copy,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (copied) strings.copied else strings.copy,
                        color = scheme.primary,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            Text(
                text = strings.diagnosticsHint,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            if (!hasData) {
                Text(
                    text = strings.diagEmpty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                return@Column
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                DiagRow(strings.diagFirmware, snapshot.firmwareVersion?.let { "v$it" } ?: "—")
                DiagRow(strings.diagRaw, snapshot.rawCounts?.toString() ?: "—")
                DiagRow(strings.diagNet, snapshot.netCounts?.toString() ?: "—")
                DiagRow(strings.diagCountsPerKg, snapshot.countsPerKg?.toString() ?: "—")
                DiagRow(
                    strings.diagBatteryMv,
                    listOfNotNull(
                        snapshot.batteryMv?.let { "$it mV" },
                        snapshot.batteryPercent?.let { "$it%" },
                    ).joinToString("  ·  ").ifEmpty { "—" },
                )
                DiagRow(
                    strings.diagTemperature,
                    snapshot.temperatureC?.let { String.format(Locale.getDefault(), "%.2f °C", it) } ?: "—",
                )
                DiagRow(
                    strings.diagResetReason,
                    snapshot.resetReason?.let { String.format(Locale.US, "0x%08X", it) } ?: "—",
                )
                DiagRow(
                    strings.diagFlags,
                    String.format(Locale.US, "0x%02X", snapshot.flags),
                    last = true,
                )
            }

            Spacer(Modifier.height(16.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FlagChip(strings.diagStable, snapshot.stable, positiveWhenOn = true)
                FlagChip(
                    strings.diagHealthy,
                    !snapshot.sensorError,
                    positiveWhenOn = true,
                )
                FlagChip(strings.diagSensorError, snapshot.sensorError, positiveWhenOn = false)
                FlagChip(strings.diagCalibrated, snapshot.calibrated, positiveWhenOn = true)
                FlagChip(strings.diagZeroCaptured, snapshot.zeroCaptured, positiveWhenOn = true)
                FlagChip(strings.diagFlashBusy, snapshot.flags and 64 != 0, positiveWhenOn = false)
                FlagChip(strings.diagPin12, snapshot.flags and 16 != 0, positiveWhenOn = false)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (snapshot.calibrated) strings.calibratedLabel() else strings.diagNotCalibrated,
                style = MaterialTheme.typography.bodySmall,
                color = if (snapshot.calibrated) palette.signal else palette.warning,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun com.antomanc.bit.ui.Strings.calibratedLabel(): String =
    if (this === com.antomanc.bit.ui.It) "Calibrazione attiva" else "Calibration active"

@Composable
private fun DiagRow(label: String, value: String, last: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = DataMono,
            color = scheme.onSurface,
        )
    }
}

@Composable
private fun FlagChip(label: String, on: Boolean, positiveWhenOn: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val palette = MaterialTheme.bitPalette
    val dot = when {
        !on -> scheme.outline
        positiveWhenOn -> palette.signal
        else -> palette.warning
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
        )
    }
}

private fun buildReport(s: ScaleSnapshot): String = buildString {
    appendLine("Bit diagnostics")
    appendLine("firmware=${s.firmwareVersion}")
    appendLine("raw=${s.rawCounts} net=${s.netCounts} countsPerKg=${s.countsPerKg}")
    appendLine("batteryMv=${s.batteryMv} battery%=${s.batteryPercent} charging=${s.charging}")
    appendLine("temperatureC=${s.temperatureC} resetReason=${s.resetReason?.let { String.format(Locale.US, "0x%08X", it) }}")
    appendLine("flags=${String.format(Locale.US, "0x%02X", s.flags)}")
    append("stable=${s.stable} sensorError=${s.sensorError} calibrated=${s.calibrated} zeroCaptured=${s.zeroCaptured}")
}
