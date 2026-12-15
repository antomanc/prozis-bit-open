"""Read diagnostics, switch off, tare, or calibrate the assembled scale."""

import argparse
import asyncio
import struct

from bleak import BleakScanner

from ble_check import DIAG, RX, TX
from connection import connect


async def diagnostics(c):
    data = await c.read_gatt_char(DIAG, use_cached=False)
    if len(data) != 20:
        raise ValueError("No diagnostic record")
    raw, reset, mv, temp, flags, version = struct.unpack("<iIHhII", data)
    return {
        "raw": raw,
        "reset": hex(reset),
        "mv": mv,
        "temp_C": temp / 4,
        "stable": bool(flags & 1),
        "healthy": bool(flags & 2),
        "sensor_error": bool(flags & 4),
        "calibrated": bool(flags & 8),
        "charging": bool(flags & 128) if version >= 5 else not bool(flags & 16),
        "pin12": int(bool(flags & 16)),
        "zero_captured": bool(flags & 32),
        "busy": bool(flags & 64),
        "version": version,
    }


async def stable(c):
    for _ in range(50):
        d = await diagnostics(c)
        if d["stable"] and d["healthy"] and not d["busy"] and d["mv"] >= 3400:
            return d
        await asyncio.sleep(0.2)
    raise RuntimeError("No stable reading or insufficient battery")


async def main():
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "command",
        choices=["info", "tare", "off", "calibrate"],
        nargs="?",
        default="info",
    )
    parser.add_argument("--grams", type=int)
    parser.add_argument("--address")
    args = parser.parse_args()
    d = await BleakScanner.find_device_by_filter(
        lambda d, a: (
            a.local_name == "PROZIS Bit Scale"
            and (not args.address or args.address == d.address)
        ),
        timeout=10,
    )
    if not d:
        raise TimeoutError("Wake the scale")
    async with connect(d) as c:
        print(await diagnostics(c))
        if args.command == "info":
            return
        if args.command != "calibrate":
            await c.write_gatt_char(
                RX, b"st" if args.command == "tare" else b"off", response=True
            )
            return
        if not args.grams or not 10 <= args.grams <= 10000:
            parser.error(
                "--grams must be an integer from 10 to 10000 within the rated capacity"
            )
        await asyncio.to_thread(
            input, "Piatto vuoto, bilancia sul piano. Premi Invio per lo zero. "
        )
        await stable(c)
        await c.write_gatt_char(RX, b"zero", response=True)
        await asyncio.sleep(0.4)
        if not (await diagnostics(c))["zero_captured"]:
            raise RuntimeError("Zero not accepted")
        await asyncio.to_thread(
            input, f"Appoggia {args.grams} g entro due minuti e premi Invio. "
        )
        await asyncio.sleep(1)
        await stable(c)
        before = await c.read_gatt_char(TX, use_cached=False)
        delta = struct.unpack_from("<i", before, 16)[0]
        if abs(delta) < 2000:
            raise ValueError("Insufficient load change")
        await c.write_gatt_char(
            RX, b"cal" + struct.pack("<H", args.grams), response=True
        )
        await asyncio.sleep(1)
        diag = await diagnostics(c)
        factor = struct.unpack_from(
            "<i", await c.read_gatt_char(TX, use_cached=False), 8
        )[0]
        if (
            diag["busy"]
            or not diag["calibrated"]
            or diag["zero_captured"]
            or abs(factor * args.grams / 1000 - delta) > 500
        ):
            raise RuntimeError("Save not confirmed")
        print("Saved counts/kg", factor)


if __name__ == "__main__":
    asyncio.run(main())
