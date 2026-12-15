# Evidence

Measured on the connected device (`SM_F971B`, Android 17, 1248×1972,
density 420) on 2026-12-15, unless noted otherwise. Test-scale readings
below come from the debug demo simulation and are labelled as such;
anything marked **live** was read from the physical scale.

## Build & tests

- `./gradlew :app:testDebugUnitTest` — BUILD SUCCESSFUL (20 tests:
  protocol encode/decode incl. signed BE grams, DIAG flag bits, `BIT1`
  status, calibration range rejection; stability window behaviour;
  formatting and dial auto-ranging).
- `./gradlew :app:assembleRelease` — BUILD SUCCESSFUL, signed APK
  `app-release.apk`, **1,682,573 bytes (~1.7 MB)** after minify + resource
  shrinking.
- `adb install -r` of the signed release APK: Success
  (`versionName 1.0.0`, `versionCode 1`, minSdk 26, targetSdk 37).

## Performance

- Cold start (`am start -W`, release APK, three runs): TotalTime
  138 ms / 132 ms / 104 ms; 197 ms on the run immediately after reinstall.

## Live scale session (release APK)

- Logcat: `connection state=2 status=0` → `services discovered status=0`
  → `stream started` → `connected to FC:55:42:8A:BF:5D` (~0.9 s from
  connectGatt to streaming).
- On-screen, live: **229 g, STABILE**, auto-save snackbar "Salvato 229 g",
  battery chip 87 %, firmware chip **FW 5**.
- Empty platform, live: 0 g, connected, 87 %, FW 5.
- Diagnostics sheet, live (DIAG polls at 1 Hz):
  - Firmware v5; raw ADC −168459; battery 4083 mV · 87 %;
    die temperature 22,25 °C; reset reason `0x00010000`; flags `0x13`
    (stable | healthy | raw P0.12 high).
  - `BIT1` status (read pre-subscription): net counts 59,
    counts/kg **1077115** — exactly the firmware factory default returned
    by `factor()` when no user calibration page exists, matching flag
    bit 3 clear ("Non calibrata" in the UI).
- Demo-mode screenshots (simulated scale, 247 g stable) verified the dial,
  history sparkline, calibration wizard (empty → loaded with 1:58
  countdown → confirmed), diagnostics, settings and both light palettes
  Copper and Mono, plus the dark Sage default.

## Protocol cross-checks against firmware sources

- `send()` in `scale.c` builds `{6, battery, mv>>8, mv, g>>8, g}` at
  60 ms cadence (400 ms when unchanged and stable) — matches
  `parseWeight`.
- `command()` accepts exactly `gwc`, `st`, `off`, `dfu`, `zero` and
  5-byte `cal`; `calibrate()` enforces 10–10000 g, 120 s zero window,
  stable, healthy, battery > 10 % — all mirrored in the wizard and in
  `ScaleProtocol.calibrate`'s `require`.
- `button()` double-click (≤ 350 ms deadline) calls
  `confirm_action(click_weight)` — the pre-click sample, matching the
  ACTION notify parse (`01`, sequence, int16 BE grams).
- Sleep: `now - activity > SEC(connected ? 300 : 35)`; `gwc`/`st`/`zero`
  and > 700-count changes refresh `activity` — basis for the 60 s
  keep-alive.

## Verified on hardware by the owner (2026-12-15)

- Single-click tare and double-click save ("the clicks both work"): both
  physical button actions confirmed working against the release APK.

## Not yet verified on hardware

- A physical calibration run (the scale
  currently reports the factory factor; running the wizard for real needs
  a known reference mass on the platform — the app-side preconditions and
  the confirm-by-polling path are unit-tested and demo-verified only).
- Charging state flips (flag bit 7 requires the charge pin to toggle;
  observed raw P0.12 high, bit 4, with the cable state at test time).
