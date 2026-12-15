package com.antomanc.bit.ui.sheets

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antomanc.bit.data.ScaleSnapshot
import com.antomanc.bit.data.WeightUnit
import com.antomanc.bit.ui.LocalStrings
import com.antomanc.bit.ui.components.BitIcons
import com.antomanc.bit.ui.formatWeight
import com.antomanc.bit.ui.theme.DataMono
import com.antomanc.bit.ui.theme.bitPalette
import com.antomanc.bit.vm.CalibrationError
import com.antomanc.bit.vm.CalibrationState
import com.antomanc.bit.vm.CalibrationStep
import kotlinx.coroutines.delay

@Composable
fun CalibrationSheet(
    state: CalibrationState,
    snapshot: ScaleSnapshot,
    unit: WeightUnit,
    connected: Boolean,
    onReference: (String) -> Unit,
    onZero: () -> Unit,
    onCapture: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val palette = MaterialTheme.bitPalette

    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state.step) {
        while (state.step == CalibrationStep.Loaded) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    val reference = state.reference.toIntOrNull()
    val referenceValid = reference != null && reference in 10..10000
    val remainingSeconds = if (state.zeroAtElapsed > 0) {
        ((120_000 - (now - state.zeroAtElapsed)).coerceAtLeast(0) / 1000)
    } else {
        0
    }

    BitSheet(onDismiss = onDismiss) {
        SheetHeader(title = strings.calTitle) {
            if (state.step == CalibrationStep.Done) {
                TextButton(onClick = onDismiss) {
                    Text(strings.calClose, color = scheme.primary)
                }
            }
        }

        Column(modifier = Modifier.padding(horizontal = 24.dp)) {
            Text(
                text = strings.calIntro,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            StepBars(state.step)
            Spacer(Modifier.height(22.dp))

            when (state.step) {
                CalibrationStep.Empty -> {
                    InstructionBlock(
                        icon = BitIcons.Sliders,
                        title = strings.calStepEmptyTitle,
                        body = strings.calStepEmptyBody,
                    )
                    Spacer(Modifier.height(18.dp))
                    ReadingWell(
                        reading = snapshot.weightGrams?.let { formatWeight(it, unit) } ?: "—",
                        stable = snapshot.stable,
                        live = connected,
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = onZero,
                        enabled = connected && snapshot.stable && !state.busy,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Text(
                            text = if (connected && !snapshot.stable) strings.settling else strings.calZero,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                CalibrationStep.Loaded -> {
                    InstructionBlock(
                        icon = BitIcons.Pulse,
                        title = strings.calStepLoadedTitle,
                        body = strings.calStepLoadedBody,
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = state.reference,
                        onValueChange = onReference,
                        label = { Text(strings.calReferenceLabel) },
                        suffix = { Text("g") },
                        singleLine = true,
                        isError = state.reference.isNotEmpty() && !referenceValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(14.dp))
                    ReadingWell(
                        reading = snapshot.weightGrams?.let { formatWeight(it, unit) } ?: "—",
                        stable = snapshot.stable,
                        live = connected,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = strings.calStepZeroedTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.signal,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "%d:%02d".format(remainingSeconds / 60, remainingSeconds % 60),
                            style = DataMono,
                            color = if (remainingSeconds < 20) palette.warning else scheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onCapture,
                        enabled = connected && snapshot.stable && referenceValid && remainingSeconds > 0 && !state.busy,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Text(
                            text = "${strings.calCapturePrefix} ${reference ?: 0} g",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                CalibrationStep.Done -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .background(palette.signal.copy(alpha = 0.12f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (state.confirmed) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = palette.signal,
                                    modifier = Modifier.size(34.dp),
                                )
                            } else {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 3.dp,
                                    color = palette.signal,
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Text(
                            text = strings.calDoneTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = scheme.onSurface,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (state.confirmed) strings.calDoneBody else strings.calConfirming,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(22.dp))
                        Button(
                            onClick = onDismiss,
                            enabled = state.confirmed,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        ) {
                            Text(strings.calClose, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                CalibrationStep.Idle -> Unit
            }

            state.error?.let { error ->
                Spacer(Modifier.height(16.dp))
                ErrorBanner(text = strings.calibrationError(error))
                if (error == CalibrationError.ZeroRejected || error == CalibrationError.ZeroExpired) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) { Text(strings.calRetry) }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun StepBars(step: CalibrationStep) {
    val scheme = MaterialTheme.colorScheme
    val active = when (step) {
        CalibrationStep.Empty -> 0
        CalibrationStep.Loaded -> 1
        CalibrationStep.Done -> 2
        CalibrationStep.Idle -> -1
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (index in 0 until 3) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(
                        if (index <= active) scheme.primary else scheme.surfaceContainerHighest,
                    ),
            )
        }
    }
}

@Composable
private fun InstructionBlock(icon: ImageVector, title: String, body: String) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(scheme.surfaceContainerHigh, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReadingWell(reading: String, stable: Boolean, live: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val palette = MaterialTheme.bitPalette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = reading,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.6).sp,
            ),
            color = if (live) scheme.onSurface else scheme.onSurface.copy(alpha = 0.35f),
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(8.dp)
                .alpha(if (live && stable) 1f else 0.4f)
                .clip(CircleShape)
                .background(if (stable) palette.signal else palette.signalMuted),
        )
    }
}

@Composable
private fun ErrorBanner(text: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.errorContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Warning,
            contentDescription = null,
            tint = scheme.onErrorContainer,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onErrorContainer,
            modifier = Modifier.weight(1f),
        )
    }
}
