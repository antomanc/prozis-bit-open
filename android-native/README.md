# Bit — native Android companion for the Prozis Bit scale

A lightweight, single-activity Kotlin/Jetpack Compose app that talks to the
Prozis Bit pocket scale over BLE. It replaces the crashing Expo/React Native
app with a native client derived **from the firmware sources**
(`firmware/nrf/scale.c`, `runtime.c`, `firmware/README.md`), not from the old
app's protocol code.

## Features

- Live weight dial with auto-ranging scale, tick ring and a stability
  indicator driven by a 2 s sliding-window tracker over the 60 ms notify
  stream.
- Tare (`st`), save, and double-click confirmation capture: the firmware
  sends the pre-click weight on the ACTION characteristic; each sequence
  number is saved at most once.
- Optional auto-save of stable readings (≥ 3 g change from the last save,
  near-zero noise ignored). All saves land in a persistent history
  (DataStore + JSON, newest first, live trace sparkline, per-entry delete,
  clear-all with confirmation).
- Full calibration wizard implementing the firmware contract exactly:
  `zero` within 120 s → `cal` + uint16 LE grams (10–10000 g), requiring
  stable, healthy, battery > 10 %, then confirming the flash write by
  polling the DIAG calibrated flag. A dropped BLE link invalidates the
  zero anchor, matching `scale.c`.
- Diagnostics sheet reading the real DIAG record (raw ADC, reset reason,
  battery mV, die temperature, flags) and the `BIT1` TX status record
  (firmware version, counts/kg, net counts), with a copyable text report.
- 60 s `gwc` keep-alive so the scale's 5-minute connected-idle sleep never
  fires mid-session.
- Units (g / oz), keep-screen-on, haptics, opt-in Material You dynamic
  colour, and three built-in palettes (Sage, Copper, Mono) — light and dark.
- English and Italian UI, following the system locale.
- Debug-only demo mode (Settings → Demo) simulating a connected scale for
  previews and screenshots.

Firmware update (DFU) is intentionally **not** in the app: see
[DECISIONS.md](DECISIONS.md).

## Build

Requires JDK 21 and the Android SDK (API 37 platform). Gradle 9.9.3 and
AGP 9.5.3 are pinned by the wrapper; the Kotlin/Compose plugin is 2.2.20
with the Compose BOM 2026.09.00 and Material3 1.5.0.

```sh
cd android-native
./gradlew :app:assembleDebug   # debug APK (applicationId …bit.debug)
./gradlew :app:assembleRelease # signed release APK (needs keystore.properties)
./gradlew :app:testDebugUnitTest
```

Release signing is configured from `keystore.properties` in this directory
(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`); a local keystore
lives in `keystore/bit-release.jks`. Both files are git-ignored — never
commit them.

`local.properties` with `sdk.dir=` is required by Gradle and also ignored.

## Layout

| Path | Role |
|---|---|
| `data/ScaleProtocol.kt` | Wire contract: UUIDs, packet parsers, command encoders |
| `data/BleScaleClient.kt` | One serialized GATT session (coroutines + Mutex) |
| `data/ScaleRepository.kt` | Scan/connect/reconnect loop, snapshot StateFlow |
| `data/StabilityTracker.kt` | 2 s stability window over the live stream |
| `data/HistoryStore.kt`, `SettingsStore.kt` | DataStore persistence |
| `vm/BitViewModel.kt` | UI state, auto-save, calibration state machine, demo mode |
| `ui/` | Compose screens, sheets, theme (3 palettes), EN/IT strings |

## BLE contract (from firmware)

Service `6e400001-…`; RX `…0002` write, TX `…0003` notify/read,
DIAG `…0004` read, ACTION `…0005` notify.

- Weight notify: `06`, battery %, mV uint16 BE, grams int16 BE.
- Confirm notify: `01`, sequence, grams int16 BE.
- DIAG 20 B LE: raw int32, RESETREAS uint32, mV + temp-quarter-°C packed,
  flags, version. Flags: bit0 stable, bit1 healthy, bit2 sensor error,
  bit3 calibrated, bit4 raw P0.12, bit5 zero captured, bit6 flash busy,
  bit7 charging.
- TX status 20 B LE: `"BIT1"`, version, counts/kg, mV, net counts — only
  refreshed by the firmware while TX is unsubscribed, so the app reads it
  before enabling notifications.
- Commands: `gwc`, `st`, `off`, `dfu`, `zero`, `cal` + uint16 LE grams.
