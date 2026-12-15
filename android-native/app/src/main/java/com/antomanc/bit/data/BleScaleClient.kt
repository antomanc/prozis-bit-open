package com.antomanc.bit.data

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.util.Log
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/**
 * One GATT session. Android permits a single outstanding GATT operation, so every
 * read/write/descriptor write is serialized through [opMutex].
 */
@SuppressLint("MissingPermission")
class BleScaleClient(
    private val context: Context,
    private val onWeight: (ScaleProtocol.WeightPacket) -> Unit,
    private val onConfirmation: (ScaleProtocol.Confirmation) -> Unit,
    private val onDisconnected: (String?) -> Unit,
    private val onStatus: (ScaleProtocol.Status) -> Unit = {},
    private val onLog: (String) -> Unit = {},
) {
    private val tag = "BitGatt"
    private val opMutex = Mutex()
    private var gatt: BluetoothGatt? = null
    private var pending: CompletableDeferred<Unit>? = null
    private var connectDeferred: CompletableDeferred<Unit>? = null
    private var discoverDeferred: CompletableDeferred<Boolean>? = null
    private var lastRead: ByteArray? = null
    private val disconnectedSignal = CompletableDeferred<Unit>()

    private var tx: BluetoothGattCharacteristic? = null
    private var rx: BluetoothGattCharacteristic? = null
    private var diag: BluetoothGattCharacteristic? = null
    private var action: BluetoothGattCharacteristic? = null

    @Volatile
    private var closed = false

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(
            gatt: BluetoothGatt,
            status: Int,
            newState: Int,
        ) {
            onLog("connection state=$newState status=$status")
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                connectDeferred?.complete(Unit)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                connectDeferred?.completeExceptionally(
                    IOException("Connection failed (status $status)"),
                )
                failPending("Disconnected")
                if (!closed && disconnectedSignal.complete(Unit)) {
                    onDisconnected(if (status == BluetoothGatt.GATT_SUCCESS) null else "status $status")
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            onLog("services discovered status=$status")
            discoverDeferred?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            completePending(status == BluetoothGatt.GATT_SUCCESS, "write ${characteristic.uuid} status $status")
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            handleRead(characteristic, status, characteristic.value)
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) {
            handleRead(characteristic, status, value)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            dispatch(characteristic.uuid, characteristic.value ?: return)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            dispatch(characteristic.uuid, value)
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            completePending(status == BluetoothGatt.GATT_SUCCESS, "descriptor ${descriptor.uuid} status $status")
        }
    }

    private fun handleRead(
        characteristic: BluetoothGattCharacteristic,
        status: Int,
        value: ByteArray?,
    ) {
        if (status == BluetoothGatt.GATT_SUCCESS) lastRead = value?.copyOf()
        completePending(status == BluetoothGatt.GATT_SUCCESS, "read ${characteristic.uuid} status $status")
    }

    private fun dispatch(uuid: java.util.UUID, value: ByteArray) {
        when (uuid) {
            ScaleProtocol.TX -> ScaleProtocol.parseWeight(value)?.let(onWeight)
            ScaleProtocol.ACTION -> ScaleProtocol.parseConfirmation(value)?.let(onConfirmation)
        }
    }

    suspend fun connect(device: BluetoothDevice) {
        closed = false
        connectDeferred = CompletableDeferred()
        val g = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            ?: throw IOException("connectGatt returned null")
        gatt = g
        withTimeout(CONNECT_TIMEOUT_MS) { connectDeferred!!.await() }
        g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)

        discoverDeferred = CompletableDeferred()
        if (!g.discoverServices()) throw IOException("discoverServices rejected")
        if (!withTimeout(DISCOVER_TIMEOUT_MS) { discoverDeferred!!.await() }) {
            throw IOException("Service discovery failed")
        }
        resolveCharacteristics(g)

        // The BIT1 status record is only refreshed by the firmware while TX is
        // unsubscribed, so read it before enabling notifications and hand the
        // counts/kg calibration factor to the repository. A retry covers the
        // first frames right after service discovery.
        var status: ScaleProtocol.Status? = null
        var attempts = 0
        while (status == null && attempts < 3) {
            status = runCatching { readStatusInternal() }
                .onFailure { onLog("status read failed: ${it.message}") }
                .getOrNull()
            attempts++
            if (status == null) kotlinx.coroutines.delay(150)
        }
        status?.let(onStatus)
        runCatching { readDiagnosticsInternal() }
            .onFailure { onLog("diagnostics read failed: ${it.message}") }

        enableNotifications(tx ?: throw IOException("TX characteristic missing"))
        enableNotifications(action ?: throw IOException("Confirm characteristic missing"))
        writeCommand(ScaleProtocol.startStream())
        onLog("stream started")
    }

    private fun resolveCharacteristics(g: BluetoothGatt) {
        val service = g.getService(ScaleProtocol.SERVICE)
            ?: throw IOException("Bit service not found")
        tx = service.getCharacteristic(ScaleProtocol.TX)
            ?: throw IOException("TX characteristic not found")
        rx = service.getCharacteristic(ScaleProtocol.RX)
            ?: throw IOException("RX characteristic not found")
        diag = service.getCharacteristic(ScaleProtocol.DIAG)
            ?: throw IOException("Diagnostics characteristic not found")
        action = service.getCharacteristic(ScaleProtocol.ACTION)
            ?: throw IOException("Confirm characteristic not found")
    }

    private suspend fun enableNotifications(characteristic: BluetoothGattCharacteristic) {
        val g = gatt ?: throw IOException("No GATT connection")
        if (!g.setCharacteristicNotification(characteristic, true)) {
            throw IOException("Could not enable notifications for ${characteristic.uuid}")
        }
        val descriptor = characteristic.getDescriptor(ScaleProtocol.CCCD)
            ?: throw IOException("CCCD missing for ${characteristic.uuid}")
        @Suppress("DEPRECATION")
        descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        runOp { g.writeDescriptor(descriptor) }
    }

    /**
     * The firmware powers off after 5 minutes connected without activity, and
     * only counts button presses, commands or a >700-count weight change as
     * activity. `gwc` refreshes that timer without touching tare or the zero
     * anchor needed by calibration.
     */
    suspend fun sendKeepAlive() = writeCommand(ScaleProtocol.startStream())

    suspend fun sendTare() = writeCommand(ScaleProtocol.tare())
    suspend fun sendZero() = writeCommand(ScaleProtocol.zero())
    suspend fun sendPowerOff() = writeCommand(ScaleProtocol.powerOff())
    suspend fun sendCalibrate(grams: Int) = writeCommand(ScaleProtocol.calibrate(grams))

    suspend fun readDiagnostics(): ScaleProtocol.Diagnostics? {
        val characteristic = diag ?: return null
        return runCatching { ScaleProtocol.parseDiagnostics(readCharacteristic(characteristic)) }
            .onFailure { onLog("diagnostics read failed: ${it.message}") }
            .getOrNull()
    }

    suspend fun readStatus(): ScaleProtocol.Status? {
        val characteristic = tx ?: return null
        return runCatching { ScaleProtocol.parseStatus(readCharacteristic(characteristic)) }
            .onFailure { onLog("status read failed: ${it.message}") }
            .getOrNull()
    }

    private suspend fun readStatusInternal(): ScaleProtocol.Status? {
        val characteristic = tx ?: return null
        return ScaleProtocol.parseStatus(readCharacteristic(characteristic))
    }

    private suspend fun readDiagnosticsInternal(): ScaleProtocol.Diagnostics? {
        val characteristic = diag ?: return null
        return ScaleProtocol.parseDiagnostics(readCharacteristic(characteristic))
    }

    private suspend fun writeCommand(command: ByteArray) {
        val characteristic = rx ?: throw IOException("RX characteristic missing")
        @Suppress("DEPRECATION")
        characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        @Suppress("DEPRECATION")
        characteristic.value = command
        runOp { gatt?.writeCharacteristic(characteristic) == true }
    }

    private suspend fun readCharacteristic(characteristic: BluetoothGattCharacteristic): ByteArray {
        lastRead = null
        runOp { gatt?.readCharacteristic(characteristic) == true }
        return lastRead ?: characteristic.value ?: throw IOException("Empty GATT read")
    }

    private suspend fun runOp(timeoutMs: Long = OPERATION_TIMEOUT_MS, start: () -> Boolean) {
        opMutex.withLock {
            val deferred = CompletableDeferred<Unit>()
            pending = deferred
            try {
                if (!start()) throw IOException("GATT operation rejected")
                withTimeout(timeoutMs) { deferred.await() }
            } finally {
                if (pending === deferred) pending = null
            }
        }
    }

    private fun completePending(success: Boolean, error: String) {
        val deferred = pending ?: return
        if (success) deferred.complete(Unit)
        else deferred.completeExceptionally(IOException(error))
    }

    private fun failPending(reason: String) {
        pending?.completeExceptionally(IOException(reason))
        pending = null
    }

    suspend fun awaitDisconnect() {
        disconnectedSignal.await()
    }

    fun disconnect() {
        closed = true
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
        gatt = null
        disconnectedSignal.complete(Unit)
    }

    fun close() = disconnect()

    private companion object {
        const val CONNECT_TIMEOUT_MS = 12_000L
        const val DISCOVER_TIMEOUT_MS = 8_000L
        const val OPERATION_TIMEOUT_MS = 3_500L
    }
}
