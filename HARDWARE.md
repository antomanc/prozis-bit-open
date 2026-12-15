# Prozis Bit Scale bring-up

## Bench wiring

The CP2102 on /dev/ttyUSB0 connects to an ESP32-D0WD-V3 revision 3.0
with 4 MiB flash. PlatformIO builds the bridge with `pio run -d firmware/bridge`.
It was written at 0x10000 using the existing ESP32 factory partition.
The ESP32 backup covers only its first MiB.

Look at the component side with the USB-C socket at the bottom. The scale
runs on its original battery. Leave the ESP32 3V3 pin disconnected.
**Black is SWDIO. Red is ground.** The original lower-left pad was damaged.
The relocated green wire is isolated at its free end.

| Position | Wire | ESP32 | Function |
| --- | --- | --- | --- |
| Upper left | Black | GPIO23 | SWDIO, verified |
| Upper center | Gray | GPIO22 | SWDCLK, verified |
| Upper right | Violet | GPIO18 | Unknown, leave as input |
| Lower left | Green | Disconnected | Unknown, do not drive |
| Lower center | Blue | GPIO21 | Unknown, leave as input |
| Lower right | Red | GND | Common ground |

Use a Python virtual environment with PlatformIO, esptool, pyserial and
bleak. Run Python tools with `python -B` from the repository root.
`python -B firmware/swd.py --pins 22 23 status` checks the target.
DPIDR 0x2BA01477, CTRL-AP 0x02880000, APPROTECTSTATUS 1, FICR PART
0x52810 and variant 0x41414430 were read over SWD. No recovery required.
Avoid `recover` (destructive) and active pin scans with the known wiring.

## Original nRF52810 layout

- 48 flash pages of 4096 bytes, 24 KiB SRAM.
- MBR and SoftDevice below 0x19000. Application vectors at 0x19000
  contain initial SP 0x20006000 and reset vector 0x19375.
- Preserve pages 0x2D000–0x2FFFF containing persistent records.
- `python -B firmware/backup.py` reads flash and UICR twice and compares
  the two captures under ~/.local/state/bit-scale. Only run it when
  the original application is installed to create a factory backup.
- The early bench diagnostics link at 0x19000. They overwrite the bootloader
  on a converted board. Use the BLE diagnostics for normal testing.

## GPIO evidence

| Pin | Original application evidence |
| --- | --- |
| P0.06 | Output high, role unknown |
| P0.07 | Blue, confirmed with a steady active-low output |
| P0.08 | Green, confirmed with a steady active-low output |
| P0.09 | Red inferred from the three-color sequence and elimination, active low |
| P0.10 | Confirmed active-low button, one press recorded, changed mask 0x2400 includes DOUT |
| P0.12 | Charger indication, sampled high / low / high across USB-C connection and removal |
| P0.13 | HX712 DOUT, 24-bit loop extracts bit 13 at 0x1E5B6 |
| P0.14 | HX712 PD_SCK, initialized at 0x1E608 |

The heartbeat publishes 0x42495431 at 0x20000000 and a 100 ms counter at
0x20000004. The diagnostic mailbox at 0x20001000 is read with
`python -B firmware/inspect_scale.py --count 5`. Add `--led` for one,
two and three flashes on P0.07, P0.08 and P0.09 respectively.
`--pulses 25`, `26` and `27` select the next HX712 conversion.
Discard settling samples after each mode switch.

## Legacy BLE check

The original device advertised as `PROZIS Bit Scale`. Subscribing to TX
and sending `gwc` to RX with `python -B firmware/ble_check.py` yielded ten
packets, including `06 41 0f 63 ff 56` and `06 41 0f 63 ff 57`.
The app interprets the last two bytes as signed big-endian grams
(−170 and −169). No tare or calibration was performed.

## Results on this board

Both factory captures matched byte for byte. SHA-256 values:

- Flash: `2d0b0161083826757aaead24ff78a66b62315476feacdd444ed1bce2d0582fa3`
- UICR: `f47a8ec3e9aff2318d896942282ad4fe37d6391c82914f54a5da8a37de1300c6`

The 56-byte heartbeat verified by readback, returned the expected signature
and advanced from 17 to 28 over a one-second wait plus SWD overhead.
The 460-byte diagnostic also verified. Only page 0x19000 was replaced.
The diagnostic runs continuously without BLE or automatic standby.

P0.13 and P0.14 are confirmed on hardware. With the board as mounted,
25 pulses yielded roughly −187500 counts every 101–102 ms, 27 pulses
roughly −187300 every 25–26 ms, and 26 pulses roughly 1126000 every
25–26 ms. These are raw codes, not calibrated grams or volts.
See [HX712, table 3](https://robu.in/wp-content/uploads/2025/02/358-HX712.pdf#page=5).

## Installed architecture

The project uses the existing MBR and SoftDevice, a resident bootloader at
0x19000, two 24 KiB application slots and two separate calibration pages.
See [firmware instructions and BLE protocol](firmware/README.md).
The original calibration candidate in the last active factory record at
0x2E0C4 is 215423 counts next to 200. Its interpretation as counts per
200 g is provisional until tested with the assembled mechanism.

The early diagnostics only replaced one page. After installing the
resident loader, restoring that single page is insufficient. Do not run
heartbeat or diagnostic binaries on the converted scale.

## Bench evidence

- The original page was restored and checked before installing recovery.
- An interrupted transfer at 4864 bytes and a modified signature both left
  version 1 running after restart.
- A signed test application stuck at its reset vector triggered the watchdog.
  Bit Recovery returned automatically with RESETREAS 0x2. The next valid
  application installed over BLE.
- A physical double click delivered 01 01 00 00 on the event characteristic.
- Charger input P0.12 went low with USB-C connected and returned high after
  removal. Full-charge behavior has not been characterized.
- The filter test trace is 60 decimated raw readings from this bench,
  not a calibrated weight series. The pour and step inputs are synthetic.

### Filter characterization

Run `python3 firmware/tests/compare_filters.py`. On the 60-point recorded
trace, raw standard deviation was 60.8 counts, median-of-three 31.95,
EMA 24.50, and the adaptive median/EMA 20.62. Two consecutive same-sign
median changes above 120 counts bypass smoothing. A synthetic ramp of
300 counts per sample then lagged by 300 counts instead of 694. The
10 g simulated step crossed 90 percent in two samples. The single 8000-count
outlier was rejected. These numbers characterize the filter only.

Factory verification after conversion compared the entire 12 KiB record
region and 4 KiB UICR by SWD against the factory captures. Both matched.

### Wireless bring-up results

The BLE stress run on application v4 used BlueZ and Bleak on Linux with
the ESP32 probe attached. It measured connection request through first
notification, excluding the initial scanner discovery. Of 100 attempts,
98 delivered a weight and passed the health check. Median successful
latency was 0.63 s and maximum was 3.58 s. Attempts 10 and 69 timed
out, followed by successful reconnections. The test utility reports each
attempt separately. Normal PC commands retry link establishment once and
never replay an issued write.

Version 5 installed over BLE, confirmed startup, reported stable ADC data
and returned ten compatible weight packets. Application payload size was
6548 bytes, leaving 17900 bytes before the signed trailer. Recovery uses
7592 bytes in its own 24576-byte region. These are binary sizes, not RAM
high-water marks. Remaining acceptance checks require the assembled scale,
known reference masses and an external current monitor. The mobile app
changes have passed TypeScript and lint checks but require a physical phone
for the full button-to-history test.

With v5 switched off by BLE command, a roughly three-second button hold
started Bit Recovery. The PC read version 5 in recovery, sent `boot` over
BLE, reconnected to version 5 and received ten zero-weight notifications
in two seconds. The ESP32 remained wired throughout. No SWD commands
were needed for this test.
