#!/usr/bin/env python3
from pathlib import Path
import re
import sys


def find_event(lines, pattern):
    matches = [re.search(pattern, line) for line in lines]
    for match in matches:
        if match is not None:
            return match
    raise SystemExit(f"Required event not found: {pattern}")


directory, scenario, before, after = sys.argv[1:]
directory = Path(directory)
events = (directory / "after.log").read_text().splitlines()
saved = find_event(events, rf"event=save pid={before} task=(\d+) draft=(\S+)")
restored = find_event(events, rf"event=create pid={after} task=(\d+) restored=true draft=(\S+)")
if saved.groups() != restored.groups():
    raise SystemExit("Restored activity did not match the saved task and draft")
exit_info = find_event(events, rf"event=past_exit pid={after} task=\d+ past_pid={before} reason=(\d+)")
reason = int(exit_info.group(1))
kernel_evidence = directory / "lmkd.log"
if scenario == "pressure" and reason != 3 and not kernel_evidence.read_text().strip():
    raise SystemExit(f"Missing evidence of low-memory reclaim, exit reason={reason}")
if scenario == "shell" and reason == 3:
    raise SystemExit("A low-memory exit is not the shell-kill control")
print(f"{scenario}: {before} → {after}, task={saved.group(1)}, draft={saved.group(2)}, exit_reason={reason}")
