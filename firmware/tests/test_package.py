"""Use an ephemeral key. No device or owner files are accessed."""

import hashlib
import importlib.util
import struct
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch


@unittest.skipUnless(
    importlib.util.find_spec("cryptography"), "Run with firmware/.venv"
)
class Package(unittest.TestCase):
    def setUp(self):
        from cryptography.hazmat.primitives.asymmetric import ec

        path = Path(__file__).resolve().parents[1] / "package_fw.py"
        spec = importlib.util.spec_from_file_location("package_fw", path)
        self.module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(self.module)
        key = ec.generate_private_key(ec.SECP256R1())
        self.public = key.public_key()
        mock = patch.object(self.module, "key", return_value=key)
        mock.start()
        self.addCleanup(mock.stop)
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.file = Path(tmp.name) / "test.bin"
        self.data = struct.pack("<II", 0x20005FC0, 0x1F0C1) + bytes(200)
        self.file.write_bytes(self.data)

    def test_signature(self):
        from cryptography.exceptions import InvalidSignature
        from cryptography.hazmat.primitives import hashes
        from cryptography.hazmat.primitives.asymmetric import ec, utils

        image = self.module.build(self.file, 42)
        self.assertEqual(len(image), 24576)
        header = image[-128:-80]
        self.assertEqual(
            struct.unpack_from("<4I", header), (0x31544942, 0x1F000, len(self.data), 42)
        )
        self.assertEqual(header[16:], hashlib.sha256(self.data).digest())
        self.assertEqual(image[-16:], bytes([255]) * 16)
        sig = utils.encode_dss_signature(
            int.from_bytes(image[-80:-48], "big"), int.from_bytes(image[-48:-16], "big")
        )
        self.public.verify(sig, header, ec.ECDSA(hashes.SHA256()))
        with self.assertRaises(InvalidSignature):
            self.public.verify(
                sig, header[:12] + bytes(4) + header[16:], ec.ECDSA(hashes.SHA256())
            )

    def test_memory_boundaries(self):
        for data in (
            b"",
            self.data + bytes(24576),
            bytes(200),
            struct.pack("<II", 0x20005FC0, 0x19001) + bytes(200),
        ):
            self.file.write_bytes(data)
            with self.assertRaises(ValueError):
                self.module.build(self.file, 1)

    def test_version(self):
        for version in (0, -1, 2**32):
            with self.assertRaises(ValueError):
                self.module.build(self.file, version)
