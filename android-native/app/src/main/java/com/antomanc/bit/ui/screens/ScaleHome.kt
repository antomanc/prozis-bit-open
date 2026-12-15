package com.antomanc.bit.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antomanc.bit.data.ConnectionPhase
import com.antomanc.bit.data.ConnectionState
import com.antomanc.bit.data.ScaleSnapshot
import com.antomanc.bit.ui.LocalStrings
import com.antomanc.bit.ui.components.BitIcons
import com.antomanc.bit.ui.components.WeightDial
import com.antomanc.bit.ui.theme.bitPalette

@Composable
fun ScaleHome(
    connection: ConnectionState,
    snapshot: ScaleSnapshot,
    unit: com.antomanc.bit.data.WeightUnit,
    modifier: Modifier = Modifier,
    onTare: () -> Unit,
    onSave: () -> Unit,
    onCalibrate: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    onRetry: () -> Unit,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
) {
    val strings = LocalStrings.current
    val connected = connection.phase == ConnectionPhase.Connected

    Column(modifier = modifier.fillMaxSize()) {
        TopBar(connection = connection, onSettings = onSettings)

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (connection.phase) {
                ConnectionPhase.PermissionRequired -> GateCard(
                    icon = Icons.Rounded.Lock,
                    title = strings.permTitle,
                    body = strings.permBody,
                    actionLabel = strings.permGrant,
                    onAction = onRequestPermissions,
                )
                ConnectionPhase.BluetoothOff -> GateCard(
                    icon = Icons.Rounded.Search,
                    title = strings.btTitle,
                    body = strings.btBody,
                    actionLabel = strings.btEnable,
                    onAction = onEnableBluetooth,
                )
                ConnectionPhase.Error -> WakeCard(
                    detail = connection.detail,
                    onRetry = onRetry,
                )
                else -> {
                    val side: Dp = minOf(
                        maxWidth,
                        maxHeight - 16.dp,
                    ).coerceAtMost(348.dp).coerceAtLeast(180.dp)
                    WeightDial(
                        grams = snapshot.weightGrams,
                        unit = unit,
                        stable = snapshot.stable,
                        live = connected,
                        modifier = Modifier.size(side),
                    )
                }
            }
        }

        if (connected) {
            StatusStrip(snapshot = snapshot)
            Spacer(Modifier.height(10.dp))
        }

        Dock(
            connected = connected,
            onTare = onTare,
            onSave = onSave,
            onCalibrate = onCalibrate,
            onHistory = onHistory,
        )
    }
}

@Composable
private fun TopBar(connection: ConnectionState, onSettings: () -> Unit) {
    val strings = LocalStrings.current
    val palette = MaterialTheme.bitPalette
    val scheme = MaterialTheme.colorScheme
    val connected = connection.phase == ConnectionPhase.Connected
    val busy = connection.phase in setOf(
        ConnectionPhase.Scanning,
        ConnectionPhase.Connecting,
        ConnectionPhase.Reconnecting,
    )
    val dotColor = when {
        connected -> palette.signal
        busy -> palette.signalMuted
        connection.phase == ConnectionPhase.Error || connection.phase == ConnectionPhase.BluetoothOff -> palette.warning
        else -> scheme.outline
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 12.dp, top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Bit",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.8).sp,
                ),
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(1.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(6.dp)
                        .background(dotColor, CircleShape),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = strings.status(connection.phase),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onSettings) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = strings.settings,
                tint = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GateCard(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    steps: List<String> = emptyList(),
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(scheme.surfaceContainerLow)
            .padding(horizontal = 26.dp, vertical = 30.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(scheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = scheme.onPrimaryContainer,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (steps.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    steps.forEachIndexed { index, step ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(scheme.surfaceContainerHighest, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = (index + 1).toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurface,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onAction,
                shape = CircleShape,
                contentPadding = ButtonDefaults.ContentPadding,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun WakeCard(detail: String?, onRetry: () -> Unit) {
    val strings = LocalStrings.current
    val steps = listOf(strings.wakeStep1, strings.wakeStep2, strings.wakeStep3)
    GateCard(
        icon = Icons.Rounded.Warning,
        title = strings.wakeTitle,
        body = detail ?: strings.wakeBody,
        actionLabel = strings.retry,
        onAction = onRetry,
        steps = steps,
    )
}

@Composable
private fun StatusStrip(snapshot: ScaleSnapshot) {
    val strings = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val palette = MaterialTheme.bitPalette

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val battery = snapshot.batteryPercent
        if (battery != null) {
            InfoChip {
                BatteryGlyph(percent = battery, charging = snapshot.charging)
                Spacer(Modifier.width(7.dp))
                Text(
                    text = "$battery%",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurface,
                )
            }
            Spacer(Modifier.width(8.dp))
        }
        if (snapshot.charging) {
            InfoChip {
                Text(
                    text = strings.charging,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.signal,
                )
            }
            Spacer(Modifier.width(8.dp))
        }
        snapshot.firmwareVersion?.let { version ->
            InfoChip {
                Text(
                    text = "FW $version",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
        }
        if (snapshot.sensorError) {
            InfoChip {
                Text(
                    text = strings.diagSensorError,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.warning,
                )
            }
        }
    }
}

@Composable
private fun InfoChip(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun BatteryGlyph(percent: Int, charging: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val palette = MaterialTheme.bitPalette
    val fill = when {
        charging -> palette.signal
        percent <= 15 -> palette.warning
        else -> scheme.onSurface
    }
    val body = scheme.outline
    val label = "$percent%"
    Canvas(
        modifier = Modifier
            .size(24.dp, 14.dp)
            .semantics { contentDescription = label },
    ) {
        val stroke = 1.4.dp.toPx()
        val capW = 2.dp.toPx()
        val bodyW = size.width - capW - stroke
        val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        drawRoundRect(
            color = body,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(bodyW - stroke, size.height - stroke),
            cornerRadius = corner,
            style = Stroke(width = stroke),
        )
        drawRoundRect(
            color = body,
            topLeft = Offset(stroke / 2f + bodyW - stroke, size.height / 4f),
            size = Size(capW, size.height / 2f),
            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
        )
        val innerPad = stroke + 1.4.dp.toPx()
        val available = bodyW - stroke - innerPad * 2f
        val level = (percent / 100f).coerceIn(0.06f, 1f)
        drawRoundRect(
            color = fill,
            topLeft = Offset(innerPad, innerPad),
            size = Size(available * level, size.height - innerPad * 2f),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
        )
    }
}

@Composable
private fun Dock(
    connected: Boolean,
    onTare: () -> Unit,
    onSave: () -> Unit,
    onCalibrate: () -> Unit,
    onHistory: () -> Unit,
) {
    val strings = LocalStrings.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 14.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DockAction(
                primary = true,
                icon = Icons.Rounded.Refresh,
                label = strings.tare,
                enabled = connected,
                onClick = onTare,
                modifier = Modifier.weight(1f),
            )
            DockAction(
                icon = BitIcons.Bookmark,
                label = strings.save,
                enabled = connected,
                onClick = onSave,
                modifier = Modifier.weight(1f),
            )
            DockAction(
                icon = BitIcons.Sliders,
                label = strings.calibrate,
                enabled = connected,
                onClick = onCalibrate,
                modifier = Modifier.weight(1f),
            )
            DockAction(
                icon = BitIcons.Clock,
                label = strings.history,
                enabled = true,
                onClick = onHistory,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DockAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (primary) scheme.primary else scheme.surfaceContainerHighest
    val content = if (primary) scheme.onPrimary else scheme.onSurface
    val alpha = if (enabled) 1f else 0.38f

    Column(
        modifier = modifier
            .height(72.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(container.copy(alpha = container.alpha * alpha))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = content.copy(alpha = alpha),
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, letterSpacing = 0.5.sp),
            color = content.copy(alpha = alpha),
            maxLines = 1,
        )
    }
}
