package com.antomanc.bit

import com.antomanc.bit.data.ScaleProtocol
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScaleProtocolTest {
    private fun bytes(vararg values: Int): ByteArray =
        ByteArray(values.size) { index -> (values[index] and 0xFF).toByte() }

    @Test
    fun `weight notification decodes battery millivolts and grams`() {
        val packet = ScaleProtocol.parseWeight(bytes(0x06, 84, 0x0F, 0xB5, 0x00, 0xF7))
        assertNotNull(packet)
        assertEquals(84, packet!!.batteryPercent)
        assertEquals(4021, packet.batteryMv)
        assertEquals(247, packet.grams)
    }

    @Test
    fun `weight notification treats grams as signed big endian`() {
        val negative = ScaleProtocol.parseWeight(bytes(0x06, 84, 0x0F, 0xB5, 0xFF, 0xF0))
        assertEquals(-16, negative!!.grams)
        val zero = ScaleProtocol.parseWeight(bytes(0x06, 84, 0x0F, 0xB5, 0x00, 0x00))
        assertEquals(0, zero!!.grams)
    }

    @Test
    fun `weight notification rejects foreign or short packets`() {
        assertNull(ScaleProtocol.parseWeight(bytes(0x01, 84, 0x0F, 0xB5, 0x00, 0xF7)))
        assertNull(ScaleProtocol.parseWeight(bytes(0x06, 84, 0x0F)))
        val unknownBattery = ScaleProtocol.parseWeight(bytes(0x06, 0xFF, 0x00, 0x00, 0x00, 0x2A))
        assertNull(unknownBattery!!.batteryPercent)
        assertNull(unknownBattery.batteryMv)
        assertEquals(42, unknownBattery.grams)
    }

    @Test
    fun `confirmation notification carries sequence and pre-click grams`() {
        val confirmation = ScaleProtocol.parseConfirmation(bytes(0x01, 0x07, 0x00, 0xC8))
        assertEquals(7, confirmation!!.sequence)
        assertEquals(200, confirmation.grams)

        val negative = ScaleProtocol.parseConfirmation(bytes(0x01, 0xFE, 0xFF, 0xEC))
        assertEquals(0xFE, negative!!.sequence)
        assertEquals(-20, negative.grams)

        assertNull(ScaleProtocol.parseConfirmation(bytes(0x06, 0x07, 0x00, 0xC8)))
        assertNull(ScaleProtocol.parseConfirmation(bytes(0x01, 0x07)))
    }

    @Test
    fun `diagnostics record decodes little endian fields`() {
        val buffer = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(1_148_332) // raw
        buffer.putInt(0x2000_0000) // reset reason
        buffer.putInt((126 shl 16) or 4021) // temperature quarter-degrees | battery mV
        buffer.putInt(0x0B) // flags: stable | healthy | calibrated
        buffer.putInt(7) // firmware version

        val diag = ScaleProtocol.parseDiagnostics(buffer.array())
        assertNotNull(diag)
        assertEquals(1_148_332, diag!!.raw)
        assertEquals(0x2000_0000L, diag.resetReason)
        assertEquals(4021, diag.batteryMv)
        assertEquals(31.5f, diag.temperatureC, 0.001f)
        assertEquals(7, diag.firmwareVersion)
        assertTrue(diag.stable)
        assertTrue(diag.healthy)
        assertFalse(diag.sensorError)
        assertTrue(diag.calibrated)
        assertFalse(diag.zeroCaptured)
        assertFalse(diag.flashBusy)
        assertFalse(diag.charging)
        assertNull(ScaleProtocol.parseDiagnostics(ByteArray(19)))
    }

    @Test
    fun `diagnostics flag bits match firmware layout`() {
        val buffer = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(0)
        buffer.putInt(0)
        buffer.putInt(0)
        buffer.putInt(0x80 or 0x40 or 0x20 or 0x10 or 0x04)
        buffer.putInt(1)
        val diag = ScaleProtocol.parseDiagnostics(buffer.array())!!
        assertTrue(diag.charging)
        assertTrue(diag.flashBusy)
        assertTrue(diag.zeroCaptured)
        assertTrue(diag.pin12High)
        assertTrue(diag.sensorError)
        assertFalse(diag.stable)
        assertFalse(diag.healthy)
        assertFalse(diag.calibrated)
    }

    @Test
    fun `status record decodes BIT1 header and counts per kg`() {
        val buffer = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("BIT1".toByteArray(Charsets.US_ASCII))
        buffer.putInt(7)
        buffer.putInt(1_186_000)
        buffer.putInt(4021)
        buffer.putInt(293_000)

        val status = ScaleProtocol.parseStatus(buffer.array())
        assertNotNull(status)
        assertEquals(7, status!!.firmwareVersion)
        assertEquals(1_186_000, status.countsPerKg)
        assertEquals(4021, status.batteryMv)
        assertEquals(293_000, status.netCounts)
        assertNull(ScaleProtocol.parseStatus(ByteArray(20)))
    }

    @Test
    fun `commands match the firmware parser`() {
        assertArrayEquals("gwc".toByteArray(Charsets.US_ASCII), ScaleProtocol.startStream())
        assertArrayEquals("st".toByteArray(Charsets.US_ASCII), ScaleProtocol.tare())
        assertArrayEquals("zero".toByteArray(Charsets.US_ASCII), ScaleProtocol.zero())
        assertArrayEquals("off".toByteArray(Charsets.US_ASCII), ScaleProtocol.powerOff())
        assertArrayEquals("dfu".toByteArray(Charsets.US_ASCII), ScaleProtocol.dfu())
    }

    @Test
    fun `calibration mass is encoded as uint16 little endian`() {
        assertArrayEquals(bytes('c'.code, 'a'.code, 'l'.code, 0xC8, 0x00), ScaleProtocol.calibrate(200))
        assertArrayEquals(bytes('c'.code, 'a'.code, 'l'.code, 0x10, 0x27), ScaleProtocol.calibrate(10_000))
        assertArrayEquals(bytes('c'.code, 'a'.code, 'l'.code, 0x0A, 0x00), ScaleProtocol.calibrate(10))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `calibration rejects masses outside firmware range`() {
        ScaleProtocol.calibrate(9)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `calibration rejects masses above firmware range`() {
        ScaleProtocol.calibrate(10_001)
    }

    @Test
    fun `service and characteristic uuids match the nrf base`() {
        assertEquals("6e400001-b5a3-f393-e0a9-e50e24dcca9e", ScaleProtocol.SERVICE.toString())
        assertEquals("6e400002-b5a3-f393-e0a9-e50e24dcca9e", ScaleProtocol.RX.toString())
        assertEquals("6e400003-b5a3-f393-e0a9-e50e24dcca9e", ScaleProtocol.TX.toString())
        assertEquals("6e400004-b5a3-f393-e0a9-e50e24dcca9e", ScaleProtocol.DIAG.toString())
        assertEquals("6e400005-b5a3-f393-e0a9-e50e24dcca9e", ScaleProtocol.ACTION.toString())
    }
}
