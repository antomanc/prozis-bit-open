"""Check the legacy Bit Scale GATT stream without sending tare."""

import asyncio

from bleak import BleakScanner

from connection import connect

RX = "6e400002-b5a3-f393-e0a9-e50e24dcca9e"
TX = "6e400003-b5a3-f393-e0a9-e50e24dcca9e"
DIAG = "6e400004-b5a3-f393-e0a9-e50e24dcca9e"


async def main():
    device = await BleakScanner.find_device_by_name("PROZIS Bit Scale", timeout=12)
    if device is None:
        raise TimeoutError("Scale not advertising")
    packets = asyncio.Queue()
    async with connect(device) as client:
        await client.start_notify(TX, lambda _, data: packets.put_nowait(data))
        await client.write_gatt_char(RX, b"gwc", response=False)
        for _ in range(10):
            data = await asyncio.wait_for(packets.get(), timeout=5)
            if len(data) < 4:
                raise ValueError(data.hex())
            grams = int.from_bytes(data[-2:], "big", signed=True)
            print(data.hex(), grams, "g", flush=True)


if __name__ == "__main__":
    asyncio.run(main())
