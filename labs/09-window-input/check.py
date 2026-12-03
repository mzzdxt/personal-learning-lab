#!/usr/bin/env python3
from pathlib import Path
import re
import sys


directory = Path(sys.argv[1])
windows = {}
records = set()
for stage in ("activity", "dialog", "returned"):
    wm = (directory / f"{stage}.wm.txt").read_text()
    input_focus = (directory / f"{stage}.input.txt").read_text()
    focus_id = re.search(r"mCurrentFocus=Window\{([0-9a-f]+) ", wm)
    record = re.search(r"mFocusedApp=ActivityRecord\{(\d+) ", wm)
    input_id = re.search(r"name='([0-9a-f]+) ", input_focus)
    if not focus_id or not record or not input_id or focus_id.group(1) != input_id.group(1):
        raise SystemExit(f"{stage}: missing focus or WMS/InputDispatcher focused windows differ")
    windows[stage] = focus_id.group(1)
    records.add(record.group(1))
    print(stage, focus_id.group(1), record.group(1), sep="\t")

if len(records) != 1 or windows["activity"] != windows["returned"] or windows["activity"] == windows["dialog"]:
    raise SystemExit("Expected the same Activity record and a distinct Dialog window")
events = (directory / "events.log").read_text().splitlines()
wanted = ("activity_focus=true", "down=activity", "dialog_focus=true", "down=dialog", "activity_focus=true")
position = 0
for line in events:
    if position < len(wanted) and line.endswith(wanted[position]):
        position += 1
if position != len(wanted):
    raise SystemExit("Did not see both input targets and the final activity focus in sequence")
