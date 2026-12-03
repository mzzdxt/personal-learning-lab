import csv
import sys


FIELDS = ("id", "version", "device", "scenario", "eligible", "duration_ms")
GROUPS = [
    # version, device, scenario, starts, missing, lowest duration, spread
    ("v1", "mid", "cold", 500, 5, 600, 120),
    ("v1", "entry", "cold", 500, 5, 1200, 150),
    ("v1", "rare", "cold", 5, 0, 900, 50),
    ("v1", "entry", "warm", 52, 0, 420, 120),
    ("v2", "mid", "cold", 1000, 10, 580, 120),
    ("v2", "entry", "cold", 42, 2, 1650, 180),
    ("v2", "rare", "cold", 4, 2, 2600, 200),
    ("v2", "entry", "warm", 52, 0, 420, 120),
    ("v1", "mid", "warm", 50, 15, 370, 100),
    ("v2", "mid", "warm", 50, 0, 375, 100),
]


writer = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
writer.writerow(FIELDS)
for version, device, scenario, count, missing, low, spread in GROUPS:
    stem = f"{version}-{device}-{scenario}"
    for i in range(count):
        row = [f"{stem}-{i}", version, device, scenario, 1, "" if i < missing else low + i * 47 % spread]
        writer.writerow(row)
        if i == count - 1:
            writer.writerow(row)  # One identical delivery retry.
    writer.writerow([f"{stem}-excluded", version, device, scenario, 0, ""])
