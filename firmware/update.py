"""Transfer a signed application to the Bit Scale recovery service."""

import argparse
import asyncio
import struct
import time
from pathlib import Path

from bleak import BleakScanner

from ble_check import DIAG, RX, TX
from connection import connect
from package_fw import SIZE


async def find(recovery=False, timeout=12, address=None):
    def match(d, a):
        if address and d.address != address:
            return False
        return a.local_name in (
            ["Bit Recovery"] if recovery else ["Bit Recovery", "PROZIS Bit Scale"]
        )

    result = await BleakScanner.find_device_by_filter(match, timeout=timeout)
    if not result:
        raise TimeoutError("Wake the scale or hold the button to enter recovery")
    return result


async def state(c):
    data = await c.read_gatt_char(TX, use_cached=False)
    if len(data) != 16 or data[:4] != b"DFU1":
        raise ValueError(f"Unexpected recovery status {data.hex()}")
    return struct.unpack("<III", data[4:])


async def enter(address=None, target_version=None):
    device = await find(address=address)
    async with connect(device) as c:
        data = await c.read_gatt_char(TX, use_cached=False)
        if data[:4] == b"DFU1":
            return device
        if data[:4] != b"BIT1":
            raise ValueError("Unknown application")
        installed = int.from_bytes(data[4:8], "little")
        if target_version is not None and target_version <= installed:
            raise ValueError(
                f"Version {target_version} must exceed installed {installed}"
            )
        for _ in range(20):
            info = await c.read_gatt_char(TX, use_cached=False)
            mv = int.from_bytes(info[12:16], "little")
            if 3400 <= mv <= 4500:
                break
            await asyncio.sleep(0.2)
        else:
            raise RuntimeError("Battery low or unavailable")
        await c.write_gatt_char(RX, b"dfu", response=True)
        await asyncio.sleep(0.5)
    return await find(True, address=device.address)


async def upload(device, image, stop=0):
    async with connect(device) as c:
        _, _, current = await state(c)
        version = struct.unpack_from("<I", image, SIZE - 116)[0]
        if version <= current:
            raise ValueError(f"Version {version} must exceed installed {current}")
        await c.write_gatt_char(RX, b"begin", response=True)
        for pos in range(0, SIZE, 16):
            if stop and pos >= stop:
                print("Test interruption at", pos)
                return
            await c.write_gatt_char(
                RX, struct.pack("<I", pos) + image[pos : pos + 16], response=False
            )
            if pos % 256 == 240:
                await asyncio.sleep(0.05)
            if pos % 4096 == 4080:
                for _ in range(80):
                    await asyncio.sleep(0.1)
                    phase, offset, _ = await state(c)
                    if phase == 5:
                        raise OSError(f"Page rejected at {offset}")
                    if phase in (1, 4) and offset == pos + 16:
                        break
                else:
                    raise TimeoutError(f"Page timeout {phase} {offset}")
                print("Staged", offset, flush=True)
        await c.write_gatt_char(RX, b"boot", response=False)
        await asyncio.sleep(0.6)


async def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("file", type=Path)
    parser.add_argument("--address")
    parser.add_argument("--interrupt", type=int, default=0)
    args = parser.parse_args()
    image = args.file.read_bytes()
    if len(image) != SIZE:
        raise ValueError("Expected signed slot")
    version = struct.unpack_from("<I", image, SIZE - 116)[0]
    d = await enter(args.address, version)
    await upload(d, image, args.interrupt)
    if args.interrupt:
        return
    await asyncio.sleep(1)
    target = await find(address=d.address)
    async with connect(target) as c:
        info = await c.read_gatt_char(TX, use_cached=False)
        if info[:4] != b"BIT1" or info[4:8] != image[SIZE - 116 : SIZE - 112]:
            raise RuntimeError(f"Update not confirmed: {info.hex()}")
        deadline = time.monotonic() + 8
        while time.monotonic() < deadline:
            diag = await c.read_gatt_char(DIAG, use_cached=False)
            if len(diag) == 20 and diag[12] & 2 and diag[16:] == info[4:8]:
                print("Healthy version", int.from_bytes(info[4:8], "little"))
                return
            await asyncio.sleep(0.25)
        raise RuntimeError("Boot confirmation missing")


if __name__ == "__main__":
    asyncio.run(main())
