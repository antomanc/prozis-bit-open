"""Owner key and signed Bit Scale application image."""

import argparse
import hashlib
import os
import struct
from pathlib import Path

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec, utils

STATE = Path.home() / ".local/state/bit-scale"
KEY = STATE / "owner.pem"
SIZE = 0x6000
BASE = 0x1F000


def key():
    return serialization.load_pem_private_key(KEY.read_bytes(), password=None)


def build(binary, version):
    data = Path(binary).read_bytes()
    if not 192 <= len(data) <= SIZE - 128 or not 0 < version <= 0xFFFFFFFF:
        raise ValueError("Bad application size or version")
    sp, pc = struct.unpack_from("<II", data)
    if sp != 0x20005FC0 or not BASE <= pc < BASE + len(data) or pc % 2 != 1:
        raise ValueError("Wrong vector table")
    head = (
        struct.pack("<4I", 0x31544942, BASE, len(data), version)
        + hashlib.sha256(data).digest()
    )
    sig = key().sign(head, ec.ECDSA(hashes.SHA256()))
    raw = b"".join(i.to_bytes(32, "big") for i in utils.decode_dss_signature(sig))
    return data.ljust(SIZE - 128, b"\xff") + head + raw + b"\xff" * 16


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--init", action="store_true")
    parser.add_argument("--version", type=int)
    args = parser.parse_args()
    if args.init:
        STATE.mkdir(mode=0o700, parents=True, exist_ok=True)
        if not KEY.exists():
            private = ec.generate_private_key(ec.SECP256R1())
            with os.fdopen(
                os.open(KEY, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600), "wb"
            ) as f:
                f.write(
                    private.private_bytes(
                        serialization.Encoding.PEM,
                        serialization.PrivateFormat.PKCS8,
                        serialization.NoEncryption(),
                    )
                )
        public = (
            key()
            .public_key()
            .public_bytes(
                serialization.Encoding.X962,
                serialization.PublicFormat.UncompressedPoint,
            )[1:]
        )
        path = Path(__file__).parent / "nrf/owner.h"
        path.write_text(
            "static const unsigned char owner[64]={"
            + ",".join(map(str, public))
            + "};\n"
        )
        print("Owner public key SHA256", hashlib.sha256(public).hexdigest())
    if args.version is not None:
        folder = Path(__file__).parent / "nrf"
        (folder / "scale.signed.bin").write_bytes(
            build(folder / "scale.bin", args.version)
        )


if __name__ == "__main__":
    main()
