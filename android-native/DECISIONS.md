# Decisions

## Native Android, separate project

The Expo app crashes on launch and its BLE layer cannot be trusted as a
spec. The replacement is a fresh Kotlin/Compose project in `android-native/`
(minSdk 26, target/compileSdk 37, AGP 9.5.3 built-in Kotlin, Material3
1.5.0). The old app is untouched.

## Protocol source of truth

Every packet format, flag bit, command string and timeout in
`data/ScaleProtocol.kt` comes from `firmware/nrf/scale.c`,
`firmware/nrf/runtime.c` and the "BLE records" table in
`firmware/README.md`. Notable derivations:

- The weight packet is big-endian while DIAG/status records are
  little-endian — confirmed in `send()` and the `diag`/`info` arrays.
- Calibration: `calibrate()` in `scale.c` refuses masses outside
  10–10000 g, requires `zero_at` within 120 s, stable, healthy and
  battery > 10 %. The wizard mirrors each precondition client-side and
  confirms success by polling DIAG bit 3 (the flash write is async;
  `flash_event()` flips the active settings page only after verify).
- `zero_at` is cleared on connect/disconnect (`run()` loop) and after
  tare, so a dropped link aborts an in-progress calibration in the UI.
- The `BIT1` status record is updated only while `!subscribed`
  (`if (connected && !subscribed) status(...)`), so it must be read
  before the CCCD write. The first release discarded this read; it now
  feeds the snapshot via `onStatus` (verified live: counts/kg 1077115,
  the firmware factory default from `factor()`, consistent with the
  calibrated flag being clear).
- Connected idle sleep is 5 min unless `activity` refreshes: button,
  commands, or a > 700-count filtered change. A 60 s `gwc` keep-alive
  reuses the start-stream command, which sets `activity = now` without
  touching tare or zero state.

## DFU stays on the PC

Sending `dfu` only reboots the scale into its resident recovery loader
(`dfu_at = now + MS(350)`). The actual update flow in `firmware/README.md`
requires the owner's private P-256 key (`~/.local/state/bit-scale/owner.pem`),
a monotonically increasing version, page-by-page staging with digest and
signature checks, and boot confirmation. Embedding that signing key in a
phone app would be a security regression, and the PC tool
(`./firmware/bit update`) already implements the whole protocol including
the `DFU1` status handshake. The app documents this in the Guide sheet's
companion docs rather than half-implementing DFU.

## No Room, no Hilt

History (≤ 500 entries) and settings live in DataStore Preferences as JSON.
Dependency injection is manual construction in `MainActivity`. This keeps
the dependency graph to Compose/Material3, lifecycle, DataStore and
coroutines — the release APK is ~1.7 MB.

## Stability is app-side

The firmware's stable flag travels in the DIAG record, which the app polls
once a second. The dial's STABLE pill instead uses a tracker over the live
60 ms notify stream (2 s window, ≤ 1 g spread, ≥ 2 g magnitude,
≥ 2 s elapsed), so the indicator is honest between polls and a fresh
connection can't claim stability instantly.

## Three palettes, one signal colour

Sage (default), Copper and Mono are full light+dark Material3 schemes plus
a small `BitPalette` for measurement-only colours. The accent reserved for
live weight is used nowhere else, which is what makes the dial read as an
instrument rather than a dashboard card. Final palette choice is a user
preference — screenshots of all three were taken on the device for it.
