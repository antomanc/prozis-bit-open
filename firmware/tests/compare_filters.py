"""Replay a decimated bench trace plus synthetic step, pour and impulse."""

from pathlib import Path
from statistics import median, pstdev

noise = [
    int(x) for x in Path(__file__).with_name("idle_counts.txt").read_text().split()
]
center = median(noise)
noise = [x - center for x in noise]


def replay(samples, mode):
    y = samples[0]
    prev = trend = 0
    for i, x in enumerate(samples):
        mid = median(samples[max(0, i - 2) : i + 1])
        if mode == "median":
            y = mid
        elif mode == "ema":
            y += int((x - y) / 4)
        elif mode in ("adaptive", "pour"):
            change = mid - y
            slope = mid - prev
            flowing = mode == "pour" and (
                (slope > 120 and trend > 120) or (slope < -120 and trend < -120)
            )
            y += change if abs(change) > 600 or flowing else int(change / 4)
            prev, trend = mid, slope
        else:
            y = x
        yield y


if __name__ == "__main__":
    for method in ["raw", "median", "ema", "adaptive", "pour"]:
        idle = list(replay(noise, method))
        impulse = list(replay([0] * 20 + [8000] + [0] * 15, method))
        step = list(replay([0] * 20 + [10771] * 30, method))[20:]
        pour = list(replay([i * 300 for i in range(100)], method))
        print(
            method,
            "idle SD (counts)",
            round(pstdev(idle), 2),
            "impulse peak",
            max(impulse),
            "90% step samples",
            next(i + 1 for i, x in enumerate(step) if x >= 9694),
            "pour lag counts",
            29700 - pour[-1],
        )
