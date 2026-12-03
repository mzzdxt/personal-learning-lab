#!/usr/bin/env python3
from pathlib import Path
import csv
import re
import sys


directory = Path(sys.argv[1])
print("scenario\twall_ms\trunning_ms\trunnable_ms\tsleep_ms\tapp_frame_gap_ms\tinput_late_ms\tanr")
for scenario in ("execute", "runnable", "binder"):
    with (directory / f"{scenario}.thread-states.csv").open() as file:
        states = list(csv.DictReader(file))
    with (directory / f"{scenario}.frame-gap.csv").open() as file:
        gap, = csv.DictReader(file)
    assert states and all(row["pid"] == row["tid"] for row in states)
    wall, = {row["wall_ms"] for row in states}
    by_state = {row["state"]: float(row["overlap_ms"]) for row in states}
    anr = "Input dispatching timed out" in (directory / f"{scenario}.anr.txt").read_text()
    log = (directory / f"{scenario}.log").read_text()
    touch = re.search(r"event=touch_down event_ms=(\d+) pid=\d+ uptime_ms=(\d+)", log)
    assert touch is not None and anr == (scenario == "binder")
    assert gap["longest_app_frame_gap_ms"] not in ("[NULL]", "")
    delay = int(touch.group(2)) - int(touch.group(1))
    running = by_state.get("Running", 0)
    runnable = by_state.get("R", 0) + by_state.get("R+", 0)
    sleeping = by_state.get("S", 0)
    if scenario == "execute":
        assert running >= 250
        baseline_runnable = runnable
    elif scenario == "runnable":
        assert runnable > baseline_runnable
    else:
        assert sleeping >= 8_000 and delay >= 5_000
    print(scenario, wall, f"{running:.2f}", f"{runnable:.2f}", f"{sleeping:.2f}",
          gap["longest_app_frame_gap_ms"], delay, anr, sep="\t")
