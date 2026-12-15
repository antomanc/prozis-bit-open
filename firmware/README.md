# Bit Scale firmware

This build targets the headless nRF52810 QFAA board in [HARDWARE.md](../HARDWARE.md).
It depends on the factory MBR and S112 6.1 interface at 0x00000–0x18FFF.
Do not install it on a blank chip or a different board from the name alone.

## Daily use

- Wake with a short press. Leave the platform unloaded for initial zero.
- Click once to tare. The scale waits for the double-click window and a stable reading.
- Double-click within 350 ms to send the pre-click weight to the companion app.
  The app saves the value once for each received confirmation. Auto-save is independent.
- Hold for 2–5 seconds and release to turn off. A longer hold requests recovery
  when the battery reading is available and above 10 percent.
- From power-up or wake, hold for about two seconds to enter **Bit Recovery**.
  This path runs before the app. A failed trial boot also enters recovery.
- Brief blue pulses indicate advertising. Green indicates a connection or tare.
  Red indicates low battery or a sensor fault. Red and green together indicate
  the charger input is active. The recovery service flashes blue every second.

The scale advertises every 30 ms for 10 seconds, then every 400 ms. It enters
System OFF after 35 seconds disconnected or 5 minutes connected without
activity. The button wakes it. The weight zero does not creep toward the load.
No current measurement has been made with the debug interface detached.

## Linux commands

From the repository root, install GNU Arm Embedded GCC with Newlib headers,
Make, Git, uv, BlueZ and Python 3.12. Run `./firmware/setup.sh` once. The script
fetches the two pinned source trees into ~/.cache/bit-scale, builds the app and
creates firmware/.venv. Normal wireless updates do not need PlatformIO or SWD.

Close the mobile connection before using the PC. Only one central connects
at a time. Wake the scale before each disconnected session. With multiple
scales nearby, pass `--address` with the intended Bluetooth address.

```sh
./firmware/bit info
./firmware/bit tare
./firmware/bit off
./firmware/bit ble_check
./firmware/bit exercise --count 10
```

For calibration, assemble the case first. Keep wires clear of the cell and
place the scale on a rigid level surface. Use a known mass within the rated
capacity. For example, with a 200 g reference:

```sh
./firmware/bit calibrate --grams 200
```

Follow the two prompts. The empty reading and loaded reading must be stable
and taken in the same BLE connection within two minutes. The slope is saved
in alternating flash pages. The ordinary tare lives only in RAM. Reboot,
test the reference again, test a second mass and check the return to zero.
Until then the factory-derived slope is provisional. The temperature is the
MCU die temperature. Battery mV is an estimate based on nominal AVDD and
the HX712 divider. The percentage is a linear approximation.

## Updating an already provisioned scale

Keep the owner's private P-256 key at ~/.local/state/bit-scale/owner.pem
with mode 0600. It is not password protected. Keep an encrypted offline
backup. Losing it requires physical SWD access to change the trust anchor.
Never commit it. The installation command uses a monotonically increasing
unsigned 32-bit version. For example, after version 5:

```sh
./firmware/bit update 6
```

This builds the current app, signs it, requests recovery, stages the image,
reconnects and checks the version and boot confirmation. For an existing
signed file use `./firmware/bit update_file /absolute/path/to/scale.signed.bin`.
If interrupted, rerun with the same version while the old image still runs.
If a trial version is already installed but failed, sign the fix with a
higher version. A healthy image normally leaves recovery after 90 seconds of
disconnection. An unconfirmed image remains in recovery until inactivity
sleep, then the button wakes recovery again.

The transport is a custom BLE protocol. The bootloader verifies ECDSA
P-256 signatures and SHA-256. BLE access itself is unpaired. Nearby clients
can read values and issue control commands. Use it in a trusted environment.
Only the application is remotely replaceable. Keep SWD available for any
bootloader or SoftDevice changes. The signing key authenticates firmware,
not BLE peers.

## Development

- `npm run test` runs host C filter tests and Python image-format tests.
  Activate firmware/.venv first for the signing tests. Use
  `python3 firmware/tests/compare_filters.py` for the trace comparison.
- `make -C firmware/nrf scale.bin` builds an unsigned application.
- `firmware/.venv/bin/python firmware/package_fw.py --init` exports the
  public key to the ignored owner.h, creating a new secret **only if missing**.
  Restore an existing owner's key first. `make -C firmware/nrf boot.bin`
  then builds the matching recovery loader.
- The ESP32 bridge is built separately with PlatformIO 6.2 and espressif32 6.10.
  See [wiring](../HARDWARE.md). Back up the target before first installation.
  On this known factory layout only, the loader goes at 0x19000 via
  `firmware/.venv/bin/python -B firmware/swd.py --pins 22 23 flash firmware/nrf/boot.bin`.
  Then install a signed application over BLE. Do not write a bare application
  over the bootloader. Never use mass erase with the factory SoftDevice.
- Restoring the original after a full conversion requires the original
  application and unused pages through 0x2CFFF, not just its first page.
  Keep both independent full captures. Backups and private keys are local.
- The SDK and micro-ecc retain their upstream licenses. No factory binary,
  signing secret, or vendor SDK is stored here.

## Flash layout

| Range (inclusive) | KiB | Purpose |
| --- | ---: | --- |
| 00000–18FFF | 100 | Original MBR + SoftDevice |
| 19000–1EFFF | 24 | Resident recovery and signature verification |
| 1F000–24FFF | 24 | Application and 128-byte trailer |
| 25000–2AFFF | 24 | Staged image with matching trailer |
| 2B000–2CFFF | 8 | Two calibration records |
| 2D000–2FFFF | 12 | Factory data, untouched |

The bootloader checks addresses, stack, length, erased gap, digest and
signature before copying changed pages. Staging survives power loss during
copy. The old application is retained through transfer, not after installation.
The first boot gets an eight-second watchdog. After two seconds of radio
operation, at least 16 ADC samples and a plausible battery reading the
application programs a confirmation word in the trailer. A reset before
confirmation selects recovery. This is recovery with a new signed image,
not automatic restoration of the previous image.

## BLE records

All characteristics use the original service UUID suffix from
[bleProtocol.ts](../hooks/bleProtocol.ts). The first 32 bits identify the role.

| UUID prefix | Role | Data |
| --- | --- | --- |
| 6e400002 | RX | ASCII gwc, st, off, dfu, zero, or cal followed by uint16 LE grams |
| 6e400003 | TX notify | 06, percent (255 unknown), mV uint16 BE, grams int16 BE |
| 6e400003 | TX read without subscription | BIT1, version, signed counts/kg, mV, signed net counts, 32-bit LE fields |
| 6e400004 | Diagnostic read | int32 raw, uint32 RESETREAS, uint16 mV, int16 quarter °C, uint32 flags, uint32 version, all LE |
| 6e400005 | Confirm notify | 01, sequence modulo 256, pre-click signed int16 BE grams |

Flags from bit 0 to 7 indicate stable, boot confirmed, sensor error, user
calibration, raw P0.12 high, zero captured, flash busy and charging.
Recovery uses the same RX/TX UUIDs. The PC sends begin and 16-byte chunks
prefixed with the byte offset, checks each 4096-byte page, then sends boot.
The read status starts with DFU1 followed by phase, offset and active version.
