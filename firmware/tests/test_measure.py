"""Run the exact C filter on a host, with fixtures from the bench."""

import ctypes
import subprocess
import tempfile
import unittest
from pathlib import Path


class Filter(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with tempfile.TemporaryDirectory() as tmp:
            lib = Path(tmp) / "measure.so"
            source = """
            #include "measure.h"
            static Measure m;
            void clear(void){m=(Measure){0};}
            int push(int x){measure(&m,x);return m.filtered;}
            void tare(void){m.zero=m.filtered;}
            int weight(int factor){return grams(&m,factor);}
            """
            subprocess.run(
                [
                    "cc",
                    "-Wall",
                    "-Werror",
                    "-fPIC",
                    "-shared",
                    "-x",
                    "c",
                    "-I",
                    str(Path(__file__).resolve().parents[1] / "nrf"),
                    "-",
                    "-o",
                    str(lib),
                ],
                input=source,
                text=True,
                check=True,
            )
            cls.c = ctypes.CDLL(str(lib))

    def setUp(self):
        self.c.clear()
        for _ in range(3):
            self.c.push(-187500)

    def test_idle_noise(self):
        for x in [-187524, -187528, -187565, -187456] * 100:
            self.c.push(x)
            self.assertEqual(self.c.weight(1077115), 0)

    def test_outlier(self):
        for x in [8300000, -187500, -187500]:
            self.assertEqual(self.c.push(x), -187500)

    def test_tare_and_removal(self):
        for _ in range(2):
            self.c.push(-187500 + 215423)
        self.assertEqual(self.c.weight(1077115), 200)
        self.c.tare()
        for _ in range(2):
            self.c.push(-187500)
        self.assertEqual(self.c.weight(1077115), -200)
        self.assertEqual(self.c.weight(-1077115), 200)

    def test_slow_pour(self):
        for i in range(501):
            self.c.push(-187500 + i * 10)
        self.assertEqual(self.c.weight(1000000), 5)

    def test_continuous_pour(self):
        for direction in (1, -1):
            self.setUp()
            for i in range(1, 101):
                result = self.c.push(-187500 + direction * i * 300)
            self.assertEqual(result, -187500 + direction * 99 * 300)

    def test_bench_trace(self):
        data = Path(__file__).with_name("idle_counts.txt").read_text()
        for x in data.split():
            self.c.push(int(x))
            self.assertEqual(self.c.weight(1077115), 0)

    def test_limits(self):
        for x in (8388606, -8388607):
            self.c.push(x)
            self.assertEqual(self.c.push(x), x)
            self.assertEqual(self.c.weight(1000000), round((x + 187500) / 1000))
