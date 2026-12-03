#!/usr/bin/env python3
from pathlib import Path
import csv
import sys


def read(path):
    with path.open() as file:
        return list(csv.DictReader(file))


directory = Path(sys.argv[1])
print("mode\tapp_frames\tmatched_surfaceflinger\tapp_deadline_missed\tui_do_frame\trender_thread\tinjected_draws")
for mode in ("ordinary", "delayed"):
    stages = {row["stage"]: int(row["count"]) for row in read(directory / f"{mode}.threads.csv")}
    frames = read(directory / f"{mode}.frame-path.csv")
    if len(frames) != len({frame["id"] for frame in frames}):
        raise SystemExit(f"{mode}: frame join duplicated an application slice")
    matches = sum(frame["sf_actual_ms"] not in ("", "[NULL]") for frame in frames)
    app_misses = sum("App Deadline Missed" in frame["app_jank"] for frame in frames)
    ui, rt = stages.get("Choreographer.doFrame", 0), stages.get("RenderThread.DrawFrame", 0)
    delayed = stages.get("RenderLab/onDrawSlow", 0)
    if not matches or not ui or not rt or bool(delayed) != (mode == "delayed"):
        raise SystemExit(f"{mode}: the expected rendering evidence was not captured")
    print(mode, len(frames), matches, app_misses, ui, rt, delayed, sep="\t")
