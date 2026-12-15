"""Read the Bit Scale diagnostic mailbox over the serial SWD bridge."""

import argparse
import struct
import time

import serial

from swd import SWD

MAILBOX = 0x20001000


def report(swd):
    values = struct.unpack("<11Ii3I", swd.block(MAILBOX, 15))
    if values[0] != 0x42495432:
        raise ValueError(f"Unexpected signature {values[0]:08x}")
    print(
        f"{values[1]} ms, input={values[2]:08x}, presses={values[3]}, "
        f"changed={values[4] & values[5]:08x}, pulses={values[6]}, "
        f"samples={values[7]}, interval={values[9]} ms, "
        f"high_after={values[10]}, raw={values[11]}, led={values[12]}",
        flush=True,
    )


def main():
    parser = argparse.ArgumentParser()
    leds = parser.add_mutually_exclusive_group()
    leds.add_argument("--led", action="store_true")
    leds.add_argument("--steady", choices=["7", "8", "9", "off"])
    parser.add_argument("--pulses", type=int, choices=[25, 26, 27])
    parser.add_argument("--count", type=int, default=1)
    args = parser.parse_args()
    with serial.Serial("/dev/ttyUSB0", 115200, timeout=3, exclusive=True) as p:
        time.sleep(1.5)
        p.reset_input_buffer()
        swd = SWD(p)
        try:
            swd.link(22, 23)
            swd.ap(0, 0, 0x23000002)
            if swd.mem(MAILBOX) != 0x42495432:
                raise ValueError("Diagnostic firmware missing")
            if args.led:
                swd.mem(MAILBOX + 48, 1)
            if args.steady:
                swd.mem(MAILBOX + 48, 0)
                swd.mem(0x50000508, 7 << 7)
                if args.steady != "off":
                    swd.mem(0x5000050C, 1 << int(args.steady))
            if args.pulses:
                swd.mem(MAILBOX + 24, args.pulses)
            for i in range(args.count):
                if i:
                    time.sleep(0.25)
                report(swd)
        finally:
            swd.command("off")


if __name__ == "__main__":
    main()
