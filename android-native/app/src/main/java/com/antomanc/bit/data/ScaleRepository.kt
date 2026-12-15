package com.antomanc.bit.data

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.SystemClock
import android.util.Log
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@SuppressLint("MissingPermission")
class ScaleRepository(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothManager = appContext.getSystemService(BluetoothManager::class.java)
    private val stability = StabilityTracker()

    private val _connection = MutableStateFlow(ConnectionState())
    val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val _snapshot = MutableStateFlow(ScaleSnapshot())
    val snapshot: StateFlow<ScaleSnapshot> = _snapshot.asStateFlow()

    private val _events = MutableSharedFlow<ScaleEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ScaleEvent> = _events.asSharedFlow()

    private var loopJob: Job? = null
    private var client: BleScaleClient? = null

    @Volatile
    private var manualStop = false

    val isConnected: Boolean
        get() = _connection.value.phase == ConnectionPhase.Connected

    fun start() {
        if (loopJob?.isActive == true) return
        manualStop = false
        loopJob = scope.launch { runLoop() }
    }

    fun stop() {
        manualStop = true
        loopJob?.cancel()
        loopJob = null
        client?.close()
        client = null
        stability.reset()
        _snapshot.update { it.copy(stable = false) }
        _connection.value = ConnectionState(ConnectionPhase.Idle)
    }

    fun restart() {
        stop()
        start()
    }

    suspend fun tare(): Boolean = command { it.sendTare() }
    suspend fun zero(): Boolean = command { it.sendZero() }
    suspend fun calibrate(grams: Int): Boolean = command { it.sendCalibrate(grams) }
    suspend fun powerOff(): Boolean = command { it.sendPowerOff() }

    suspend fun refreshDiagnostics(): ScaleProtocol.Diagnostics? {
        val current = client ?: return null
        val diagnostics = current.readDiagnostics() ?: return null
        _snapshot.update { snapshot ->
            snapshot.copy(
                rawCounts = diagnostics.raw,
                resetReason = diagnostics.resetReason,
                batteryMv = diagnostics.batteryMv.takeIf { it > 0 } ?: snapshot.batteryMv,
                temperatureC = diagnostics.temperatureC,
                flags = diagnostics.flags,
                charging = diagnostics.charging,
                sensorError = diagnostics.sensorError,
                calibrated = diagnostics.calibrated,
                zeroCaptured = diagnostics.zeroCaptured,
                firmwareVersion = diagnostics.firmwareVersion,
            )
        }
        return diagnostics
    }

    suspend fun refreshStatus(): ScaleProtocol.Status? {
        val current = client ?: return null
        val status = current.readStatus() ?: return null
        applyStatus(status)
        return status
    }

    private fun applyStatus(status: ScaleProtocol.Status) {
        _snapshot.update { snapshot ->
            snapshot.copy(
                firmwareVersion = status.firmwareVersion,
                countsPerKg = status.countsPerKg,
                batteryMv = status.batteryMv.takeIf { it > 0 } ?: snapshot.batteryMv,
                netCounts = status.netCounts,
            )
        }
    }

    private suspend fun command(block: suspend (BleScaleClient) -> Unit): Boolean {
        val current = client ?: return false
        return runCatching { block(current) }.isSuccess
    }

    private suspend fun runLoop() {
        var attempt = 0
        while (scope.isActive && !manualStop) {
            val adapter = bluetoothManager?.adapter
            if (adapter == null || !adapter.isEnabled) {
                _connection.value = ConnectionState(ConnectionPhase.BluetoothOff)
                return
            }
            try {
                _connection.value = ConnectionState(ConnectionPhase.Scanning)
                val result = scanForScale() ?: throw IOException(
                    "Scale not found. Turn it on and keep it close.",
                )
                if (manualStop) return
                _connection.value = ConnectionState(
                    ConnectionPhase.Connecting,
                    rssi = result.rssi,
                )
                val session = BleScaleClient(
                    context = appContext,
                    onWeight = ::handleWeight,
                    onConfirmation = ::handleConfirmation,
                    onStatus = ::applyStatus,
                    onDisconnected = { reason -> log("disconnected: ${reason ?: "remote"}") },
                    onLog = ::log,
                )
                client = session
                session.connect(result.device)
                attempt = 0
                _connection.value = ConnectionState(ConnectionPhase.Connected, rssi = result.rssi)
                log("connected to ${result.device.address}")
                val keepAlive = scope.launch {
                    while (isActive) {
                        delay(KEEPALIVE_MS)
                        runCatching { session.sendKeepAlive() }
                            .onFailure { log("keepalive failed: ${it.message}") }
                    }
                }
                try {
                    session.awaitDisconnect()
                } finally {
                    keepAlive.cancel()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                log("connection attempt failed: ${error.message}")
                _connection.value = ConnectionState(
                    ConnectionPhase.Error,
                    detail = error.message ?: "Connection failed",
                )
            } finally {
                client?.close()
                client = null
                stability.reset()
                _snapshot.update { it.copy(stable = false) }
            }

            if (manualStop) break
            attempt++
            if (attempt > MAX_ATTEMPTS) {
                _connection.value = ConnectionState(
                    ConnectionPhase.Error,
                    detail = "Scale not reachable. Turn it on and retry.",
                )
                break
            }
            _connection.value = ConnectionState(ConnectionPhase.Reconnecting)
            delay(600L * attempt)
        }
    }

    private fun handleWeight(packet: ScaleProtocol.WeightPacket) {
        val now = SystemClock.elapsedRealtime()
        val stable = stability.update(packet.grams, now)
        _snapshot.update { current ->
            current.copy(
                weightGrams = packet.grams,
                batteryPercent = packet.batteryPercent ?: current.batteryPercent,
                batteryMv = packet.batteryMv ?: current.batteryMv,
                stable = stable,
                lastPacketAt = System.currentTimeMillis(),
                recentGrams = (current.recentGrams + packet.grams).takeLast(48),
            )
        }
    }

    private fun handleConfirmation(confirmation: ScaleProtocol.Confirmation) {
        _events.tryEmit(
            ScaleEvent.Confirmation(confirmation.grams, confirmation.sequence),
        )
    }

    private suspend fun scanForScale(): ScanResult? {
        val adapter = bluetoothManager?.adapter ?: return null
        val scanner: BluetoothLeScanner = adapter.bluetoothLeScanner ?: return null
        return withTimeoutOrNull(SCAN_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val finished = AtomicBoolean(false)
                val callback = object : ScanCallback() {
                    override fun onScanResult(callbackType: Int, result: ScanResult) {
                        if (!isScale(result)) return
                        if (finished.compareAndSet(false, true)) {
                            runCatching { scanner.stopScan(this) }
                            if (continuation.isActive) continuation.resume(result)
                        }
                    }

                    override fun onBatchScanResults(results: MutableList<ScanResult>) {
                        results.firstOrNull(::isScale)?.let { result ->
                            if (finished.compareAndSet(false, true)) {
                                runCatching { scanner.stopScan(this) }
                                if (continuation.isActive) continuation.resume(result)
                            }
                        }
                    }

                    override fun onScanFailed(errorCode: Int) {
                        if (finished.compareAndSet(false, true)) {
                            if (continuation.isActive) {
                                continuation.resumeWithException(
                                    IOException("BLE scan failed ($errorCode)"),
                                )
                            }
                        }
                    }
                }
                continuation.invokeOnCancellation {
                    runCatching { scanner.stopScan(callback) }
                }
                val settings = ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build()
                scanner.startScan(null, settings, callback)
            }
        }
    }

    private fun isScale(result: ScanResult): Boolean {
        val advertisedName = result.scanRecord?.deviceName
        val deviceName = runCatching { result.device.name }.getOrNull()
        if (advertisedName.equals(ScaleProtocol.DEVICE_NAME, ignoreCase = true)) return true
        if (deviceName.equals(ScaleProtocol.DEVICE_NAME, ignoreCase = true)) return true
        return result.scanRecord?.serviceUuids?.any { it.uuid == ScaleProtocol.SERVICE } == true
    }

    private fun log(message: String) {
        Log.d("BitScale", message)
    }

    private companion object {
        const val SCAN_TIMEOUT_MS = 12_000L
        const val MAX_ATTEMPTS = 3
        const val KEEPALIVE_MS = 60_000L
    }
}
