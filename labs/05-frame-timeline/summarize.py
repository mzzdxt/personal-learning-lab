#!/usr/bin/env python3
from collections import Counter
import csv
import math
from pathlib import Path
import sys


directory = Path(sys.argv[1])
print("mode\tframes\twith_expected\tp95_overrun_ms\tapp_deadline_missed\tcomposition_deadline_missed\trow_prepare_slices")
for mode in ("compose_inline", "compose_prepared", "recycler"):
    with (directory / f"{mode}.frames.csv").open() as source:
        frames = list(csv.DictReader(source))
    with (directory / f"{mode}.stages.csv").open() as source:
        stages = {row["stage"]: int(row["slices"]) for row in csv.DictReader(source)}
    if len({frame["id"] for frame in frames}) != len(frames):
        raise SystemExit(f"Frame join produced duplicate application slices for {mode}")
    counts = Counter(frame["jank_type"] for frame in frames)
    overruns = sorted(float(frame["overrun_ms"]) for frame in frames if frame["overrun_ms"] not in {"", "[NULL]"})
    if not frames or not overruns:
        raise SystemExit(f"No application FrameTimeline samples for {mode}")
    prepared = stages.get("FeedRow.prepare", 0)
    if bool(prepared) != (mode == "compose_inline"):
        raise SystemExit(f"Unexpected row preparation on the scroll path for {mode}")
    app = sum(count for label, count in counts.items() if "App Deadline Missed" in label)
    display = sum(count for label, count in counts.items() if "SurfaceFlinger" in label and "Deadline Missed" in label)
    p95 = overruns[math.ceil(len(overruns) * 0.95) - 1]
    print(mode, len(frames), len(overruns), p95, app, display, prepared, sep="\t")
