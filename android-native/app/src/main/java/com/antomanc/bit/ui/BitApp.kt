package com.antomanc.bit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antomanc.bit.BuildConfig
import com.antomanc.bit.data.ConnectionPhase
import com.antomanc.bit.ui.screens.ScaleHome
import com.antomanc.bit.ui.sheets.CalibrationSheet
import com.antomanc.bit.ui.sheets.DiagnosticsSheet
import com.antomanc.bit.ui.sheets.GuideSheet
import com.antomanc.bit.ui.sheets.HistorySheet
import com.antomanc.bit.ui.sheets.SettingsSheet
import com.antomanc.bit.ui.theme.BitTheme
import com.antomanc.bit.vm.BitViewModel
import com.antomanc.bit.vm.CalibrationStep
import com.antomanc.bit.vm.UiMessage

enum class SheetKind { History, Settings, Diagnostics, Guide }

@Composable
fun BitApp(
    vm: BitViewModel,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val locale = configuration.locales[0]
    val strings = remember(locale) { stringsFor(locale) }

    val settings by vm.settings.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val calibration by vm.calibration.collectAsStateWithLifecycle()

    var sheet by remember { mutableStateOf<SheetKind?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current

    // Keep the panel awake only while it is actually useful.
    val view = LocalView.current
    val keepAwake = settings.keepScreenOn && connection.phase == ConnectionPhase.Connected
    DisposableEffect(keepAwake) {
        view.keepScreenOn = keepAwake
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(vm) {
        vm.messages.collect { message ->
            val text = when (message) {
                is UiMessage.Saved -> strings.saved(formatWeight(message.grams, vm.settings.value.unit))
                is UiMessage.Tared -> strings.tareDone
                is UiMessage.Zeroed -> strings.zeroDone
                is UiMessage.CommandFailed -> strings.commandFailed(message.what)
                UiMessage.DuplicateIgnored -> strings.duplicateIgnored
                UiMessage.NothingToSave -> strings.nothingToSave
            }
            if (vm.settings.value.haptics && message is UiMessage.Saved) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message = text, duration = SnackbarDuration.Short)
        }
    }

    CompositionLocalProvider(LocalStrings provides strings) {
        BitTheme(themeChoice = settings.theme, dynamicColor = settings.dynamicColor) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    ScaleHome(
                        connection = connection,
                        snapshot = snapshot,
                        unit = settings.unit,
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding(),
                        onTare = vm::tare,
                        onSave = vm::saveCurrent,
                        onCalibrate = vm::openCalibration,
                        onHistory = { sheet = SheetKind.History },
                        onSettings = { sheet = SheetKind.Settings },
                        onRetry = vm::retry,
                        onRequestPermissions = onRequestPermissions,
                        onEnableBluetooth = onEnableBluetooth,
                    )

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 118.dp),
                    )
                }

                when (sheet) {
                    SheetKind.History -> HistorySheet(
                        history = history,
                        recent = snapshot.recentGrams,
                        unit = settings.unit,
                        onDelete = vm::deleteEntry,
                        onClear = vm::clearHistory,
                        onDismiss = { sheet = null },
                    )
                    SheetKind.Settings -> SettingsSheet(
                        settings = settings,
                        demoAvailable = BuildConfig.DEBUG,
                        onUnit = vm::setUnit,
                        onAutoSave = vm::setAutoSave,
                        onDynamicColor = vm::setDynamicColor,
                        onKeepScreenOn = vm::setKeepScreenOn,
                        onHaptics = vm::setHaptics,
                        onTheme = vm::setTheme,
                        onDemo = {
                            sheet = null
                            vm.startDemo()
                        },
                        onDiagnostics = { sheet = SheetKind.Diagnostics },
                        onGuide = { sheet = SheetKind.Guide },
                        onDismiss = { sheet = null },
                    )
                    SheetKind.Diagnostics -> DiagnosticsSheet(
                        snapshot = snapshot,
                        onDismiss = { sheet = null },
                    )
                    SheetKind.Guide -> GuideSheet(onDismiss = { sheet = null })
                    null -> Unit
                }

                if (calibration.step != CalibrationStep.Idle) {
                    CalibrationSheet(
                        state = calibration,
                        snapshot = snapshot,
                        unit = settings.unit,
                        connected = connection.phase == ConnectionPhase.Connected,
                        onReference = vm::setReference,
                        onZero = vm::calibrationZero,
                        onCapture = vm::calibrationCapture,
                        onDismiss = vm::dismissCalibration,
                    )
                }
            }
        }
    }
}
