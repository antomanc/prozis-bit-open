package com.antomanc.bit.data

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/**
 * The wire contract implemented by firmware/nrf/scale.c and runtime.c.
 *
 * All multi-byte values on the nRF side are little-endian except the live weight
 * notification, which is deliberately big-endian for the legacy app.
 */
object ScaleProtocol {
    val SERVICE: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
    val RX: UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
    val TX: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
    val DIAG: UUID = UUID.fromString("6e400004-b5a3-f393-e0a9-e50e24dcca9e")
    val ACTION: UUID = UUID.fromString("6e400005-b5a3-f393-e0a9-e50e24dcca9e")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val DEVICE_NAME = "PROZIS Bit Scale"

    data class WeightPacket(
        val batteryPercent: Int?,
        val batteryMv: Int?,
        val grams: Int,
    )

    data class Confirmation(
        val sequence: Int,
        val grams: Int,
    )

    data class Diagnostics(
        val raw: Int,
        val resetReason: Long,
        val batteryMv: Int,
        val temperatureC: Float,
        val flags: Int,
        val firmwareVersion: Int,
    ) {
        val stable: Boolean get() = flags and 1 != 0
        val healthy: Boolean get() = flags and 2 != 0
        val sensorError: Boolean get() = flags and 4 != 0
        val calibrated: Boolean get() = flags and 8 != 0
        val pin12High: Boolean get() = flags and 16 != 0
        val zeroCaptured: Boolean get() = flags and 32 != 0
        val flashBusy: Boolean get() = flags and 64 != 0
        val charging: Boolean get() = flags and 128 != 0
    }

    data class Status(
        val firmwareVersion: Int,
        val countsPerKg: Int,
        val batteryMv: Int,
        val netCounts: Int,
    )

    fun parseWeight(data: ByteArray): WeightPacket? {
        if (data.size < 6 || (data[0].toInt() and 0xFF) != 0x06) return null
        val battery = data[1].toInt() and 0xFF
        val mv = ((data[2].toInt() and 0xFF) shl 8) or (data[3].toInt() and 0xFF)
        val rawGrams = ((data[4].toInt() and 0xFF) shl 8) or (data[5].toInt() and 0xFF)
        val grams = if (rawGrams and 0x8000 != 0) rawGrams - 0x10000 else rawGrams
        return WeightPacket(
            batteryPercent = battery.takeIf { it in 0..100 },
            batteryMv = mv.takeIf { it > 0 },
            grams = grams,
        )
    }

    fun parseConfirmation(data: ByteArray): Confirmation? {
        if (data.size < 4 || (data[0].toInt() and 0xFF) != 0x01) return null
        val sequence = data[1].toInt() and 0xFF
        val raw = ((data[2].toInt() and 0xFF) shl 8) or (data[3].toInt() and 0xFF)
        val grams = if (raw and 0x8000 != 0) raw - 0x10000 else raw
        return Confirmation(sequence, grams)
    }

    fun parseDiagnostics(data: ByteArray): Diagnostics? {
        if (data.size < 20) return null
        val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val raw = buffer.int
        val reset = buffer.int.toLong() and 0xFFFFFFFFL
        val mvTemperature = buffer.int
        val flags = buffer.int
        val version = buffer.int
        val mv = mvTemperature and 0xFFFF
        val quarterC = (mvTemperature shr 16).toShort().toInt()
        return Diagnostics(
            raw = raw,
            resetReason = reset,
            batteryMv = mv,
            temperatureC = quarterC / 4f,
            flags = flags,
            firmwareVersion = version,
        )
    }

    fun parseStatus(data: ByteArray): Status? {
        if (data.size < 20) return null
        if (String(data, 0, 4, Charsets.US_ASCII) != "BIT1") return null
        val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        buffer.position(4)
        val version = buffer.int
        val countsPerKg = buffer.int
        val mv = buffer.int and 0xFFFF
        val net = buffer.int
        return Status(version, countsPerKg, mv, net)
    }

    fun startStream(): ByteArray = "gwc".toByteArray(Charsets.US_ASCII)
    fun tare(): ByteArray = "st".toByteArray(Charsets.US_ASCII)
    fun zero(): ByteArray = "zero".toByteArray(Charsets.US_ASCII)
    fun powerOff(): ByteArray = "off".toByteArray(Charsets.US_ASCII)
    fun dfu(): ByteArray = "dfu".toByteArray(Charsets.US_ASCII)

    fun calibrate(grams: Int): ByteArray {
        require(grams in 10..10000) { "Calibration mass must be between 10 g and 10000 g" }
        return byteArrayOf(
            'c'.code.toByte(),
            'a'.code.toByte(),
            'l'.code.toByte(),
            (grams and 0xFF).toByte(),
            ((grams shr 8) and 0xFF).toByte(),
        )
    }
}
