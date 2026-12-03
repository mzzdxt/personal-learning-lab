#!/usr/bin/env python3
import argparse
from pathlib import Path
import re


ROOT = "TaskProbeActivity"
OVERLAY = "TaskOverlayActivity"
CASES = {
    "standard": ("create", [ROOT, ROOT]),
    "top": ("new_intent", [ROOT]),
    "buried_top": ("create", [ROOT, OVERLAY, ROOT]),
    "clear": ("create", [ROOT]),
    "clear_top": ("new_intent", [ROOT]),
}


def check(scenario, directory):
    events = [
        dict(field.split("=", 1) for field in line.split())
        for line in (directory / f"{scenario}.log").read_text().splitlines()
    ]
    candidates = [event for event in events if event["component"] == ROOT]
    original, = [event for event in candidates if event["event"] == "create" and event["stage"] == "initial"]
    final, = [
        event for event in candidates
        if event["event"] in {"create", "new_intent"} and event["stage"] == "final"
    ]
    if not any(event["event"] == "settled" and event["instance"] == final["instance"] for event in candidates):
        raise SystemExit(f"{scenario}: final activity did not resume")
    if len({event["task"] for event in events}) != 1:
        raise SystemExit(f"{scenario}: callbacks crossed task boundaries")
    stack = re.findall(r"\.(TaskProbeActivity|TaskOverlayActivity)\b",
                       (directory / f"{scenario}.stack.txt").read_text())
    expected_event, expected_stack = CASES[scenario]
    if (final["event"], stack) != (expected_event, expected_stack):
        raise SystemExit(f"{scenario}: unexpected event and task stack: {final}, {stack}")
    reused = original["instance"] == final["instance"]
    if reused != (expected_event == "new_intent"):
        raise SystemExit(f"{scenario}: instance identity disagrees with callback")
    print(scenario, final["task"], final["event"], reused, " > ".join(stack), sep="\t")


def main():
    parser = argparse.ArgumentParser(description="Correlate task history and Activity instance callbacks.")
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()
    print("case\ttask\tcallback\treused\tstack_top_to_bottom")
    for scenario in CASES:
        check(scenario, args.directory)


if __name__ == "__main__":
    main()
