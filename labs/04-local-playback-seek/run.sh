#!/usr/bin/env bash
set -euo pipefail

lab_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
"$lab_dir/../03-decode-to-surface/run.sh"

python3 - "$lab_dir/../03-decode-to-surface/out" <<'PYTHON'
from decimal import Decimal
import json
from pathlib import Path
from sys import argv

reports = Path(argv[1])
packets = json.loads((reports / "packets.json").read_text())["packets"]
frames = json.loads((reports / "frames.json").read_text())["frames"]
target = Decimal("2.400000")
sync_pts = [Decimal(packet["pts_time"]) for packet in packets if "K" in packet["flags"]]
previous = max(pts for pts in sync_pts if pts <= target)
following = min(pts for pts in sync_pts if pts >= target)
closest = min((previous, following), key=lambda pts: abs(pts - target))
exact = min(Decimal(frame["pts_time"]) for frame in frames if Decimal(frame["pts_time"]) >= target)

assert (previous, following, closest, exact) == tuple(map(Decimal, ("2", "3", "2", "2.4")))
print(f"Requested {target}s")
print(f"Adjacent sync samples: {previous}s, {following}s")
print(f"Closest sync: {closest}s; offset {closest - target:+f}s")
print(f"First frame at or after the requested PTS: {exact}s; offset {exact - target:+f}s")
PYTHON
