"""Retry Bluetooth link establishment once. Never replay a command."""

import asyncio
from contextlib import asynccontextmanager

from bleak import BleakClient
from bleak.exc import BleakError


@asynccontextmanager
async def connect(device):
    for attempt in range(2):
        client = BleakClient(device, timeout=8)
        try:
            await client.connect()
            break
        except (BleakError, TimeoutError):
            if client.is_connected:
                await client.disconnect()
            if attempt:
                raise
            print("Connection failed, retrying once...", flush=True)
            await asyncio.sleep(1)
    try:
        yield client
    finally:
        if client.is_connected:
            await client.disconnect()
