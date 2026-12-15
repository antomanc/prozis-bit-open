package com.antomanc.bit.data

enum class ConnectionPhase {
    Idle,
    Scanning,
    Connecting,
    Connected,
    Reconnecting,
    BluetoothOff,
    PermissionRequired,
    Error,
}

data class ConnectionState(
    val phase: ConnectionPhase = ConnectionPhase.Idle,
    val detail: String? = null,
    val rssi: Int? = null,
)

data class ScaleSnapshot(
    val weightGrams: Int? = null,
    val batteryPercent: Int? = null,
    val batteryMv: Int? = null,
    val stable: Boolean = false,
    val charging: Boolean = false,
    val sensorError: Boolean = false,
    val calibrated: Boolean = false,
    val zeroCaptured: Boolean = false,
    val firmwareVersion: Int? = null,
    val rawCounts: Int? = null,
    val netCounts: Int? = null,
    val countsPerKg: Int? = null,
    val temperatureC: Float? = null,
    val resetReason: Long? = null,
    val flags: Int = 0,
    val lastPacketAt: Long = 0L,
    val recentGrams: List<Int> = emptyList(),
)

enum class SaveSource {
    Manual,
    Auto,
    DoubleClick,
    SaveAndTare,
}

data class HistoryEntry(
    val id: Long,
    val grams: Int,
    val timestamp: Long,
    val source: SaveSource,
)

enum class WeightUnit {
    Grams,
    Ounces,
}

enum class ThemeChoice {
    Sage,
    Copper,
    Mono,
}

data class AppSettings(
    val unit: WeightUnit = WeightUnit.Grams,
    val autoSave: Boolean = true,
    val dynamicColor: Boolean = false,
    val keepScreenOn: Boolean = true,
    val haptics: Boolean = true,
    val theme: ThemeChoice = ThemeChoice.Sage,
)

sealed interface ScaleEvent {
    data class Confirmation(val grams: Int, val sequence: Int) : ScaleEvent
    data class Notice(val text: String) : ScaleEvent
    data class Failure(val text: String) : ScaleEvent
}
