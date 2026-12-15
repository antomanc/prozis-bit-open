"""Read and compare two independent captures of Bit Scale flash and UICR."""

import hashlib
import time
from pathlib import Path

import serial

from swd import SWD


def main():
    root = Path.home() / ".local/state/bit-scale" / time.strftime("%Y%m%d-%H%M%S")
    root.mkdir(mode=0o700, parents=True)
    print(root)
    with serial.Serial("/dev/ttyUSB0", 115200, timeout=3, exclusive=True) as p:
        time.sleep(1.5)
        p.reset_input_buffer()
        b = SWD(p)
        for run in range(2):
            b.link(22, 23)
            if not b.status():
                raise ValueError("Protected")
            b.ap(0, 0, 0x23000002)
            if b.mem(0x10000100) != 0x52810:
                raise ValueError("Wrong chip")
            print("GPIO", hex(b.mem(0x50000504)), hex(b.mem(0x50000510)))
            print("CNF", [(i, hex(b.mem(0x50000700 + 4 * i))) for i in range(32)])
            for name, start, size in [
                ("uicr", 0x10001000, 4096),
                ("flash", 0, 192 * 1024),
            ]:
                path = root / f"{name}-{run}.bin"
                with path.open("xb") as f:
                    for addr in range(start, start + size, 1024):
                        f.write(b.block(addr))
                        if (addr + 1024) % 32768 == 0:
                            print(hex(addr + 1024))
                print(name, hashlib.sha256(path.read_bytes()).hexdigest())
                if run and path.read_bytes() != (root / f"{name}-0.bin").read_bytes():
                    raise ValueError(f"{name} mismatch")
            b.command("off")


if __name__ == "__main__":
    main()
