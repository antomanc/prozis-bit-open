"""Measure reconnects through to the first real weight notification."""

import argparse
import asyncio
import statistics
import time

from bleak import BleakClient, BleakScanner
from bleak.exc import BleakError

from ble_check import RX, TX
from control import diagnostics


async def cycle(device):
    start = time.monotonic()
    q = asyncio.Queue()
    async with BleakClient(device, timeout=8) as c:
        await c.start_notify(TX, lambda _, data: q.put_nowait(data))
        await c.write_gatt_char(RX, b"gwc", response=False)
        packet = await asyncio.wait_for(q.get(), 3)
        latency = time.monotonic() - start
        if len(packet) != 6 or packet[0] != 6:
            raise ValueError(packet.hex())
        state = await diagnostics(c)
        if not state["healthy"] or state["sensor_error"]:
            raise ValueError(state)
    return latency


async def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--count", type=int, default=10)
    parser.add_argument("--address")
    args = parser.parse_args()
    times = []
    device = await BleakScanner.find_device_by_filter(
        lambda d, a: (
            a.local_name == "PROZIS Bit Scale"
            and (not args.address or args.address == d.address)
        ),
        timeout=10,
    )
    if not device:
        raise TimeoutError("Scale not advertising")
    for i in range(args.count):
        try:
            t = await cycle(device)
            times.append(t)
            print(i + 1, round(t, 3), flush=True)
        except (BleakError, TimeoutError, ValueError) as err:
            print(i + 1, repr(err), flush=True)
            if i + 1 - len(times) > 4:
                break
        await asyncio.sleep(0.15)
    if times:
        print(
            "successful",
            len(times),
            "median",
            statistics.median(times),
            "max",
            max(times),
        )
    if len(times) != args.count:
        raise SystemExit(1)


if __name__ == "__main__":
    asyncio.run(main())
