<h1 align="center">⚖️ Prozis Bit Open</h1>

<p align="center">
  <strong>A cheap Bluetooth pocket scale, rebuilt end to end.</strong><br>
  Custom nRF52810 firmware · signed wireless updates · native Android app
</p>

<p align="center">
  <img alt="Android — Kotlin / Jetpack Compose" src="https://img.shields.io/badge/Android-Kotlin_%2F_Compose-1F5C4A?style=flat-square">
  <img alt="Firmware — nRF52810" src="https://img.shields.io/badge/Firmware-nRF52810-2A6F97?style=flat-square">
  <img alt="Release APK size" src="https://img.shields.io/badge/Release_APK-1.7_MiB-9A5B2C?style=flat-square">
  <img alt="Cold start" src="https://img.shields.io/badge/Cold_start-~130_ms-5B5BD6?style=flat-square">
  <img alt="No account, no ads, no tracking" src="https://img.shields.io/badge/Account·Ads·Tracking-none-111111?style=flat-square">
</p>

<p align="center">
  <a href="android-native/README.md">Android app</a> ·
  <a href="firmware/README.md">Firmware &amp; updates</a> ·
  <a href="HARDWARE.md">Board &amp; wiring</a> ·
  <a href="#-ble-protocol">BLE protocol</a>
</p>

---

<p align="center">
  <a href="android-native/README.md">
    <img src="docs/screenshots/bit-dial.jpg" alt="Bit Android app — live weight dial reading 247 g, stable" width="280">
  </a>
  <br><sub><i>The new native app: live dial, stability pill, battery + firmware at a glance. Screenshot from demo mode.</i></sub>
</p>

This repo is a full teardown-to-product rebuild of the **Prozis Bit** pocket scale: the original hardware's pinout and BLE protocol were reverse-engineered, then replaced with open firmware that adds a double-click "confirm" gesture, signed over-the-air updates, and a calibration system — plus a new lightweight Android companion built against the firmware spec, not the old app.

> **Coming from the old repo?** [simple-prozis-bit-scale](https://github.com/antomanc/simple-prozis-bit-scale) is archived and redirects here. The Expo/React Native app still in this tree is superseded by [`android-native/`](android-native/README.md) and kept for reference.

---

## 📱 The app — `android-native/`

A single-activity Kotlin/Jetpack Compose/Material3 client. No account, no ads, no tracking, nothing leaves the phone.

<p align="center">
  <img src="docs/screenshots/bit-dial-light.jpg" alt="Dial in the light Sage palette" width="210">
  <img src="docs/screenshots/bit-history.jpg" alt="History with live trace sparkline" width="210">
  <img src="docs/screenshots/bit-diagnostics.jpg" alt="Diagnostics sheet with raw ADC, temperature and flags" width="210">
</p>

| | |
|---|---|
| 🎛️ **Live dial** | Auto-ranging arc + tick ring; a 2 s sliding-window stability tracker over the 60 ms stream drives the STABLE pill |
| 👆 **Tare** | One tap (`st`) — or click the physical button |
| 💾 **Save three ways** | Manual save, auto-save of stable readings (≥ 3 g change), and the scale's **double-click**: the firmware sends the pre-click weight and the app saves it once per sequence |
| 🧮 **Calibration wizard** | `zero` → load a known mass (10 g–10 kg) within 120 s → `cal`, with every firmware precondition checked client-side and success confirmed by polling the DIAG calibrated flag |
| 🔬 **Diagnostics** | Raw ADC, net counts, counts/kg, battery mV/%, die temperature, reset reason and all flag bits — copyable as a text report |
| 🎨 **Three palettes** | Sage (default), Copper, Mono — light & dark, plus opt-in Material You. English & Italian |
| 🔋 **Never sleeps mid-weigh** | 60 s `gwc` keep-alive matches the firmware's 5-minute connected-idle timer |

**Size & speed:** signed release APK **1.7 MiB** after minify/shrink; cold start **~130 ms**. Protocol details, decisions and measured evidence: [`android-native/README.md`](android-native/README.md) · [`DECISIONS.md`](android-native/DECISIONS.md) · [`EVIDENCE.md`](android-native/EVIDENCE.md).

```sh
cd android-native
./gradlew :app:assembleDebug    # debug APK
./gradlew :app:assembleRelease  # signed release (needs local keystore.properties)
./gradlew :app:testDebugUnitTest
```

---

## 🔩 The firmware — `firmware/`

Custom application for the headless nRF52810 board, with a resident signed-recovery loader. Full guide: [`firmware/README.md`](firmware/README.md).

- **Double-click confirm** — click twice within 350 ms and the scale sends the pre-click weight to the app (ACTION characteristic).
- **Signed wireless updates** — ECDSA P-256 + SHA-256 verified, page-staged, power-loss safe; a failed trial boot falls back to recovery instead of bricking.
- **Calibration in flash** — dual-page records with checksums; the ordinary tare lives only in RAM.
- **Sane power** — advertises fast for 10 s, then slow; sleeps after 35 s disconnected or 5 min connected-idle. The zero never creeps toward the load.

```sh
./firmware/setup.sh                 # one-time: toolchain + pinned sources
./firmware/bit info                 # version, battery, raw readings
./firmware/bit tare                 # remote tare
./firmware/bit calibrate --grams 200
./firmware/bit update 6             # build, sign, stage, install, confirm
```

> ⚠️ **Trust model:** firmware updates are signed with the owner's private P-256 key (kept locally, never in this repo — losing it means SWD access to re-anchor trust). BLE itself is **unpaired**: nearby clients can read values and issue control commands. Use it in a trusted environment.

---

## 🎛️ Using the scale

| Gesture | What happens |
|---|---|
| Short press | Wake — it advertises for 10 s, then slows down |
| Click once | Tare (waits out the double-click window) |
| Double-click ≤ 350 ms | Send the pre-click weight to the app, which saves it |
| Hold 2–5 s, release | Power off |
| Hold > 5 s | Request recovery (not shutdown) |
| Hold ~2 s from wake | Enter **Bit Recovery** directly |

LEDs: brief blue pulses = advertising · green = connected/tare · red = low battery or sensor fault · red+green = charger attached · blue blink every second = recovery.

---

## 📡 BLE protocol

Nordic-UART-style service `6e400001-b5a3-f393-e0a9-e50e24dcca9e`. Full record layouts in [`firmware/README.md`](firmware/README.md#ble-records).

| UUID | Role | Payload |
|---|---|---|
| `…0002` RX | Write | `gwc` · `st` · `off` · `dfu` · `zero` · `cal` + uint16 LE grams |
| `…0003` TX notify | Live weight | `06`, battery %, mV uint16 BE, grams int16 BE |
| `…0003` TX read | Status (pre-subscription) | `BIT1`, version, counts/kg, mV, net counts — 32-bit LE |
| `…0004` DIAG read | Diagnostics | raw int32, RESETREAS, mV + temp¼°C, flags, version — LE |
| `…0005` ACTION notify | Double-click confirm | `01`, sequence, pre-click grams int16 BE |

**DIAG flags:** bit0 stable · bit1 healthy · bit2 sensor error · bit3 calibrated · bit4 raw P0.12 · bit5 zero captured · bit6 flash busy · bit7 charging.

---

## 🗂️ Repository map

| Path | What |
|---|---|
| [`android-native/`](android-native/README.md) | 📱 Native Android app (current companion) |
| [`firmware/`](firmware/README.md) | 🔩 nRF52810 firmware, signed recovery, PC tools, ESP32 SWD bridge |
| [`HARDWARE.md`](HARDWARE.md) | 🔌 Verified pinout, bench wiring, flash layout |
| `app/`, `components/`, `hooks/` | 🗄️ Legacy Expo/React Native app — superseded, kept for reference |
| `docs/screenshots/` | App screenshots used above |

---

## ⚠️ Before you flash anything

- **Back up first.** The loader path (`firmware/swd.py`), factory-page preservation and the "never mass-erase / never write a bare app over the bootloader" rules are spelled out in [`HARDWARE.md`](HARDWARE.md) and [`firmware/README.md`](firmware/README.md#development). Read them before touching SWD.
- **Calibration:** assemble the case, use a rigid level surface and a known mass within capacity; verify with a second mass and check the return to zero.
- No factory binary, signing secret, or vendor SDK is stored in this repo. The SDK and micro-ecc retain their upstream licenses.

---

<p align="center">
  <sub>Built by <a href="https://github.com/antomanc">Antonio Mancini</a> · <a href="https://www.antomanc.com">antomanc.com</a> · <a href="https://github.com/antomanc">More projects ↗</a></sub>
</p>
