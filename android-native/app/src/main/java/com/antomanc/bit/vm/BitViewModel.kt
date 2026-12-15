package com.antomanc.bit.vm

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.antomanc.bit.BuildConfig
import com.antomanc.bit.data.BlePermissions
import com.antomanc.bit.data.ConnectionPhase
import com.antomanc.bit.data.ConnectionState
import com.antomanc.bit.data.HistoryEntry
import com.antomanc.bit.data.HistoryStore
import com.antomanc.bit.data.SaveSource
import com.antomanc.bit.data.ScaleEvent
import com.antomanc.bit.data.ScaleRepository
import com.antomanc.bit.data.ScaleSnapshot
import com.antomanc.bit.data.SettingsStore
import com.antomanc.bit.data.ThemeChoice
import com.antomanc.bit.data.WeightUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class CalibrationStep { Idle, Empty, Loaded, Done }

data class CalibrationState(
    val step: CalibrationStep = CalibrationStep.Idle,
    val reference: String = "200",
    val zeroAtElapsed: Long = 0L,
    val busy: Boolean = false,
    val error: CalibrationError? = null,
    val confirmed: Boolean = false,
)

enum class CalibrationError {
    ZeroRejected,
    NotStable,
    NotHealthy,
    LowBattery,
    MassOutOfRange,
    ZeroExpired,
    ZeroMissing,
    Failed,
}

sealed interface UiMessage {
    data class Saved(val grams: Int, val source: SaveSource) : UiMessage
    data object Tared : UiMessage
    data object Zeroed : UiMessage
    data class CommandFailed(val what: String) : UiMessage
    data object DuplicateIgnored : UiMessage
    data object NothingToSave : UiMessage
}

class BitViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = ScaleRepository(application)
    private val historyStore = HistoryStore(application)
    private val settingsStore = SettingsStore(application)

    private val _snapshot = MutableStateFlow(ScaleSnapshot())
    val snapshot: StateFlow<ScaleSnapshot> = _snapshot.asStateFlow()

    private val _connection = MutableStateFlow(ConnectionState())
    val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    val settings: StateFlow<com.antomanc.bit.data.AppSettings> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.antomanc.bit.data.AppSettings())

    private val realHistory: StateFlow<List<HistoryEntry>> = historyStore.entries
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _demo = MutableStateFlow(false)
    val demo: StateFlow<Boolean> = _demo.asStateFlow()

    private val _demoHistory = MutableStateFlow<List<HistoryEntry>>(emptyList())

    val history: StateFlow<List<HistoryEntry>> =
        combine(_demo, realHistory, _demoHistory) { demo, real, fake ->
            if (demo) fake else real
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _calibration = MutableStateFlow(CalibrationState())
    val calibration: StateFlow<CalibrationState> = _calibration.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private var pollJob: Job? = null
    private var demoJob: Job? = null
    private var lastConfirmSequence: Int = -1
    private var lastAutoSavedGrams: Int? = null
    private var running = false
    private val idGenerator = AtomicLong(System.currentTimeMillis())

    init {
        viewModelScope.launch {
            repo.snapshot.collect { snapshot ->
                if (_demo.value) return@collect
                _snapshot.value = snapshot
                maybeAutoSave(snapshot)
            }
        }
        viewModelScope.launch {
            repo.connection.collect { connection ->
                if (_demo.value) return@collect
                _connection.value = connection
                syncDiagnosticsPolling(connection.phase == ConnectionPhase.Connected)
            }
        }
        viewModelScope.launch {
            repo.events.collect(::handleEvent)
        }
        viewModelScope.launch {
            _connection.collect { state ->
                // The firmware clears its zero anchor on every connect/disconnect,
                // so a dropped link invalidates the calibration in progress.
                if (state.phase != ConnectionPhase.Connected &&
                    _calibration.value.step == CalibrationStep.Loaded
                ) {
                    _calibration.value = _calibration.value.copy(
                        step = CalibrationStep.Empty,
                        zeroAtElapsed = 0L,
                        error = CalibrationError.ZeroMissing,
                    )
                }
            }
        }
    }

    // ---------------------------------------------------------------------
    // Lifecycle / connection
    // ---------------------------------------------------------------------

    fun start() {
        if (_demo.value) return
        val context = getApplication<Application>()
        if (!BlePermissions.has(context)) {
            _connection.value = ConnectionState(ConnectionPhase.PermissionRequired)
            return
        }
        if (!BlePermissions.bluetoothEnabled(context)) {
            _connection.value = ConnectionState(ConnectionPhase.BluetoothOff)
            return
        }
        running = true
        repo.start()
    }

    fun stop() {
        running = false
        pollJob?.cancel()
        pollJob = null
        demoJob?.cancel()
        demoJob = null
        repo.stop()
        if (_demo.value) {
            _demo.value = false
            _snapshot.value = ScaleSnapshot()
            _connection.value = ConnectionState(ConnectionPhase.Idle)
        }
    }

    fun retry() {
        pollJob?.cancel()
        if (_demo.value) {
            startDemo()
            return
        }
        repo.restart()
    }

    fun onPermissionResult(granted: Boolean) {
        if (granted) start() else _connection.value = ConnectionState(ConnectionPhase.PermissionRequired)
    }

    fun onBluetoothEnabledChanged(enabled: Boolean) {
        if (_demo.value) return
        if (!enabled) {
            _connection.value = ConnectionState(ConnectionPhase.BluetoothOff)
            repo.stop()
        } else if (running) {
            repo.restart()
        }
    }

    // ---------------------------------------------------------------------
    // Commands
    // ---------------------------------------------------------------------

    fun tare() {
        launchCommand("tare") { repo.tare() }
    }

    private fun launchCommand(name: String, block: suspend () -> Boolean) {
        viewModelScope.launch {
            if (_demo.value) {
                when (name) {
                    "tare" -> {
                        _snapshot.value = _snapshot.value.copy(weightGrams = 0, recentGrams = emptyList())
                        _messages.tryEmit(UiMessage.Tared)
                    }
                    "zero" -> {
                        _snapshot.value = _snapshot.value.copy(weightGrams = 0, recentGrams = emptyList())
                        _messages.tryEmit(UiMessage.Zeroed)
                    }
                    "save" -> saveCurrent()
                    "off" -> {
                        _messages.tryEmit(UiMessage.CommandFailed("power off"))
                    }
                }
                return@launch
            }
            val ok = block()
            if (ok) {
                when (name) {
                    "tare" -> _messages.tryEmit(UiMessage.Tared)
                    "zero" -> _messages.tryEmit(UiMessage.Zeroed)
                }
            } else {
                _messages.tryEmit(UiMessage.CommandFailed(name))
            }
        }
    }

    fun zero() = launchCommand("zero") { repo.zero() }

    fun powerOff() = launchCommand("off") { repo.powerOff() }

    fun saveCurrent() {
        val snapshot = _snapshot.value
        val grams = snapshot.weightGrams
        val fresh = snapshot.lastPacketAt > 0 && System.currentTimeMillis() - snapshot.lastPacketAt < 15_000
        if (grams == null || !fresh) {
            _messages.tryEmit(UiMessage.NothingToSave)
            return
        }
        addEntry(grams, SaveSource.Manual)
    }

    private fun addEntry(grams: Int, source: SaveSource) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val entry = HistoryEntry(
                id = idGenerator.incrementAndGet() + now,
                grams = grams,
                timestamp = now,
                source = source,
            )
            if (_demo.value) {
                _demoHistory.value = (listOf(entry) + _demoHistory.value).take(500)
            } else {
                historyStore.add(entry)
            }
            _messages.tryEmit(UiMessage.Saved(grams, source))
        }
    }

    fun deleteEntry(id: Long) {
        viewModelScope.launch {
            if (_demo.value) {
                _demoHistory.value = _demoHistory.value.filterNot { it.id == id }
            } else {
                historyStore.remove(id)
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            if (_demo.value) _demoHistory.value = emptyList() else historyStore.clear()
        }
    }

    // ---------------------------------------------------------------------
    // Settings
    // ---------------------------------------------------------------------

    fun setUnit(unit: WeightUnit) = viewModelScope.launch { settingsStore.setUnit(unit) }
    fun setAutoSave(value: Boolean) = viewModelScope.launch { settingsStore.setAutoSave(value) }
    fun setDynamicColor(value: Boolean) = viewModelScope.launch { settingsStore.setDynamicColor(value) }
    fun setKeepScreenOn(value: Boolean) = viewModelScope.launch { settingsStore.setKeepScreenOn(value) }
    fun setHaptics(value: Boolean) = viewModelScope.launch { settingsStore.setHaptics(value) }
    fun setTheme(value: ThemeChoice) = viewModelScope.launch { settingsStore.setTheme(value) }

    // ---------------------------------------------------------------------
    // Calibration
    // ---------------------------------------------------------------------

    fun openCalibration() {
        _calibration.value = CalibrationState(step = CalibrationStep.Empty)
    }

    fun dismissCalibration() {
        _calibration.value = CalibrationState()
    }

    fun setReference(text: String) {
        val digits = text.filter { it.isDigit() }.take(5)
        _calibration.value = _calibration.value.copy(reference = digits, error = null)
    }

    fun calibrationZero() {
        val state = _calibration.value
        if (state.busy) return
        _calibration.value = state.copy(busy = true, error = null)
        viewModelScope.launch {
            val ok = if (_demo.value) {
                _snapshot.value = _snapshot.value.copy(weightGrams = 0, zeroCaptured = true, recentGrams = emptyList())
                true
            } else {
                repo.zero()
            }
            _calibration.value = _calibration.value.copy(
                busy = false,
                step = if (ok) CalibrationStep.Loaded else CalibrationStep.Empty,
                zeroAtElapsed = if (ok) SystemClock.elapsedRealtime() else 0L,
                error = if (ok) null else CalibrationError.ZeroRejected,
            )
        }
    }

    fun calibrationCapture() {
        val state = _calibration.value
        if (state.busy) return
        val grams = state.reference.toIntOrNull()
        val snapshot = _snapshot.value
        val error = when {
            grams == null || grams !in 10..10000 -> CalibrationError.MassOutOfRange
            state.zeroAtElapsed == 0L -> CalibrationError.ZeroMissing
            SystemClock.elapsedRealtime() - state.zeroAtElapsed > 120_000 -> CalibrationError.ZeroExpired
            snapshot.sensorError -> CalibrationError.NotHealthy
            snapshot.batteryPercent != null && snapshot.batteryPercent <= 10 -> CalibrationError.LowBattery
            !snapshot.stable -> CalibrationError.NotStable
            else -> null
        }
        if (error != null) {
            _calibration.value = state.copy(error = error)
            return
        }
        _calibration.value = state.copy(busy = true, error = null)
        viewModelScope.launch {
            val ok = if (_demo.value) true else repo.calibrate(grams!!)
            if (!ok) {
                _calibration.value = _calibration.value.copy(busy = false, error = CalibrationError.Failed)
                return@launch
            }
            _calibration.value = _calibration.value.copy(busy = false, step = CalibrationStep.Done)
            // Firmware writes the slope to flash asynchronously and only then
            // flips the calibrated flag, so confirm by polling diagnostics.
            var confirmed = false
            var attempts = 0
            while (attempts < 8 && !confirmed) {
                delay(350)
                attempts++
                val diag = if (_demo.value) null else repo.refreshDiagnostics()
                confirmed = if (_demo.value) true else diag?.calibrated == true
            }
            _calibration.value = _calibration.value.copy(confirmed = confirmed)
            if (confirmed) {
                _snapshot.value = _snapshot.value.copy(
                    calibrated = true,
                    zeroCaptured = false,
                    firmwareVersion = if (_demo.value) 7 else _snapshot.value.firmwareVersion,
                )
            } else {
                _calibration.value = _calibration.value.copy(
                    step = CalibrationStep.Loaded,
                    error = CalibrationError.Failed,
                )
            }
        }
    }

    // ---------------------------------------------------------------------
    // Internal
    // ---------------------------------------------------------------------

    private fun handleEvent(event: ScaleEvent) {
        when (event) {
            is ScaleEvent.Confirmation -> {
                if (event.sequence == lastConfirmSequence) {
                    _messages.tryEmit(UiMessage.DuplicateIgnored)
                    return
                }
                lastConfirmSequence = event.sequence
                if (abs(event.grams) >= 1) addEntry(event.grams, SaveSource.DoubleClick)
            }
            is ScaleEvent.Notice -> Unit
            is ScaleEvent.Failure -> _messages.tryEmit(UiMessage.CommandFailed(event.text))
        }
    }

    private fun maybeAutoSave(snapshot: ScaleSnapshot) {
        val grams = snapshot.weightGrams ?: return
        if (abs(grams) < 2) {
            lastAutoSavedGrams = null
            return
        }
        if (!snapshot.stable || abs(grams) < 3) return
        val autoSave = settings.value.autoSave
        if (!autoSave) return
        val previous = lastAutoSavedGrams
        if (previous != null && abs(previous - grams) < 3) return
        lastAutoSavedGrams = grams
        addEntry(grams, SaveSource.Auto)
    }

    private fun syncDiagnosticsPolling(active: Boolean) {
        if (!active || _demo.value) {
            pollJob?.cancel()
            pollJob = null
            return
        }
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            var tick = 0
            while (isActive && !_demo.value) {
                delay(1000)
                if (_connection.value.phase != ConnectionPhase.Connected) break
                repo.refreshDiagnostics()
                if (tick % 5 == 0) repo.refreshStatus()
                tick++
            }
        }
    }

    // ---------------------------------------------------------------------
    // Debug-only demo simulation
    // ---------------------------------------------------------------------

    fun startDemo() {
        if (!BuildConfig.DEBUG) return
        repo.stop()
        pollJob?.cancel()
        demoJob?.cancel()
        _demo.value = true
        demoJob = viewModelScope.launch { runDemo() }
    }

    private suspend fun runDemo() {
        if (_demoHistory.value.isEmpty()) {
            val now = System.currentTimeMillis()
            _demoHistory.value = listOf(
                HistoryEntry(now - 1_800_000, 247, now - 1_800_000, SaveSource.DoubleClick),
                HistoryEntry(now - 5_400_000, 186, now - 5_400_000, SaveSource.Auto),
                HistoryEntry(now - 86_400_000, 24, now - 86_400_000, SaveSource.DoubleClick),
                HistoryEntry(now - 93_600_000, 412, now - 93_600_000, SaveSource.Manual),
                HistoryEntry(now - 172_800_000, -12, now - 172_800_000, SaveSource.Auto),
            )
        }
        _connection.value = ConnectionState(ConnectionPhase.Connected, rssi = -62)
        val base = ScaleSnapshot(
            batteryPercent = 84,
            batteryMv = 4021,
            stable = true,
            calibrated = true,
            firmwareVersion = 7,
            rawCounts = 1_148_332,
            netCounts = 293_000,
            countsPerKg = 1_186_000,
            temperatureC = 31.5f,
            resetReason = 0x2000_0000L,
            flags = 0x0B,
            charging = false,
        )
        // Ramp up, settle, then hold with sub-gram jitter so the UI can be judged
        // in its real determined state.
        val ramp = listOf(0, 38, 96, 151, 198, 229, 241, 245)
        for ((index, grams) in ramp.withIndex()) {
            if (!currentCoroutineContext().isActive) return
            val now = System.currentTimeMillis()
            _snapshot.value = base.copy(
                weightGrams = grams,
                stable = false,
                lastPacketAt = now,
                recentGrams = (ramp.take(index + 1)),
            )
            delay(220)
        }
        var t = 0
        while (currentCoroutineContext().isActive) {
            val now = System.currentTimeMillis()
            val jitter = when (t % 6) { 0 -> 0; 1 -> 1; 2 -> 0; 3 -> -1; 4 -> 0; else -> 0 }
            val grams = 247 + jitter
            _snapshot.value = base.copy(
                weightGrams = grams,
                stable = true,
                lastPacketAt = now,
                recentGrams = (_snapshot.value.recentGrams + grams).takeLast(48),
            )
            t++
            delay(400)
        }
    }
}
