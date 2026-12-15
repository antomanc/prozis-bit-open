"""Serial SWD client for the Bit Scale ESP32 bridge."""

import argparse
import time
from pathlib import Path

import serial


class SWD:
    def __init__(self, port):
        self.port = port

    def command(self, cmd):
        self.port.write(f"{cmd}\n".encode())
        lines = []
        while True:
            line = self.port.readline()
            if not line:
                raise TimeoutError(cmd)
            if line.strip() == b"END":
                return lines
            lines.append(line.decode().strip())

    def x(self, req, data=0):
        self.port.write(f"x {req:x} {data:x}\n".encode())
        reply = self.port.readline().split()
        if len(reply) != 2 or reply[0] != b"1":
            raise OSError(f"SWD request {req:x}: {reply}")
        return int(reply[1], 16)

    def link(self, clk, dio):
        if self.command(f"link {clk} {dio}") != [
            f"CLK={clk} DIO={dio} ACK=1 ID=2ba01477"
        ]:
            raise OSError("DPIDR mismatch")
        self.x(0, 0x1E)  # ABORT: clear sticky errors
        self.x(8, 0)
        self.x(4, 0x50000000)
        for _ in range(50):
            if self.x(6) & 0xA0000000 == 0xA0000000:
                return
        raise TimeoutError("Debug power up")

    def ap(self, index, addr, data=None):
        self.x(8, index << 24 | (addr & 0xF0))
        self.x(1 | (addr & 12) | (2 if data is None else 0), data or 0)
        return self.x(14)  # RDBUFF completes posted transfer

    def status(self):
        ctrl = self.ap(1, 0xFC)
        print(f"CTRL-AP IDR={ctrl:08x}")
        if ctrl != 0x02880000:
            raise ValueError("Unexpected CTRL-AP")
        status = self.ap(1, 12)
        print(f"APPROTECTSTATUS={status:08x}")
        if status not in (0, 1):
            raise ValueError("Invalid protection status")
        return status

    def wait(self, read, expected, seconds=3):
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            if read() == expected:
                return
        raise TimeoutError("Target not ready")

    def recover(self):
        if self.status() != 0:
            raise ValueError("Target already unlocked")
        self.ap(1, 4, 1)
        self.wait(lambda: self.ap(1, 8), 0, 15)
        self.ap(1, 0, 1)
        self.ap(1, 0, 0)
        self.ap(1, 4, 0)
        time.sleep(0.1)

    def mem(self, addr, data=None):
        if addr % 4:
            raise ValueError("Unaligned address")
        self.ap(0, 4, addr)
        return self.ap(0, 12, data)

    def block(self, addr, count=256):
        self.ap(0, 0, 0x23000012)
        self.ap(0, 4, addr)
        self.x(15)
        data = bytearray()
        for i in range(1, count, 24):
            n = min(count - i, 24)
            self.port.write(b"x f 0\n" * n)
            for _ in range(n):
                line = self.port.readline().split()
                if len(line) != 2 or line[0] != b"1":
                    raise OSError((hex(addr), line))
                data.extend(int(line[1], 16).to_bytes(4, "little"))
        data.extend(self.x(14).to_bytes(4, "little"))
        return data

    def flash(self, path, base=0x19000):
        data = Path(path).read_bytes()
        if base < 0 or base % 4096 or not data or base + len(data) > 192 * 1024:
            raise ValueError("Invalid binary size")
        data += b"\xff" * (-len(data) % 4)
        self.mem(0xE000EDF0, 0xA05F0003)
        self.wait(lambda: self.mem(0xE000EDF0) & 0x20000, 0x20000)

        def ready():
            self.wait(lambda: self.mem(0x4001E400), 1)

        try:
            self.mem(0x4001E504, 2)
            ready()
            for page in range(0, len(data), 4096):
                self.mem(0x4001E508, base + page)
                ready()
            self.mem(0x4001E504, 1)
            ready()
            # MEM-AP increments TAR within a 1 KiB window. The serial link
            # spaces writes by milliseconds, well over a word program time.
            self.ap(0, 0, 0x23000012)
            for offset in range(0, len(data), 1024):
                self.ap(0, 4, base + offset)
                for i in range(offset, min(offset + 1024, len(data)), 4):
                    self.x(13, int.from_bytes(data[i : i + 4], "little"))
                self.x(14)
                ready()
        finally:
            self.mem(0x4001E504, 0)
            ready()
        for i in range(0, len(data), 1024):
            chunk = data[i : i + 1024]
            if self.block(base + i, len(chunk) // 4) != chunk:
                raise OSError(f"Verify failed at {i:#x}")
        print(f"Verified {len(data)} bytes")
        # Reset while halted so no instruction from the old PC is executed.
        self.ap(1, 0, 1)
        self.ap(1, 0, 0)
        time.sleep(0.1)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", type=lambda s: int(s, 0), default=0x19000)
    parser.add_argument("--port", default="/dev/ttyUSB0")
    parser.add_argument("--pins", type=int, nargs=2, metavar=("CLK", "DIO"))
    parser.add_argument(
        "cmd",
        choices=[
            "matrix",
            "pins",
            "probe",
            "scan",
            "slow",
            "status",
            "recover",
            "read",
            "write",
            "flash",
        ],
    )
    parser.add_argument("args", nargs="*")
    args = parser.parse_args()
    with serial.Serial(args.port, 115200, timeout=3, exclusive=True) as port:
        # Reset the ESP32 via CP2102 and drain bootloader output before parsing.
        port.dtr = False
        port.rts = True
        time.sleep(0.15)
        port.rts = False
        time.sleep(1.3)
        port.reset_input_buffer()
        swd = SWD(port)
        try:
            if args.cmd in ("matrix", "pins", "probe", "slow", "scan"):
                print(*swd.command(args.cmd), sep="\n")
                return
            if not args.pins:
                parser.error("--pins CLK DIO required")
            swd.link(*args.pins)
            if args.cmd == "recover":
                swd.recover()
                swd.link(*args.pins)
            if not swd.status():
                print("Protected")
                return
            swd.ap(0, 0, 0x23000002)
            part = swd.mem(0x10000100)
            print(f"PART={part:08x}")
            if part != 0x52810:
                raise ValueError("Unexpected MCU")
            if args.cmd == "flash":
                if len(args.args) != 1:
                    parser.error("Expected one binary path")
                swd.flash(args.args[0], args.base)
            elif args.cmd in ("read", "write"):
                if len(args.args) != (1 if args.cmd == "read" else 2):
                    parser.error("Expected address and optional write value")
                print(hex(swd.mem(*(int(v, 0) for v in args.args))))
        finally:
            swd.command("off")


if __name__ == "__main__":
    main()
