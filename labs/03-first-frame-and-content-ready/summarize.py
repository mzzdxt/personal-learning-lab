#!/usr/bin/env python3
import argparse
from pathlib import Path
import re


def first_match(pattern, contents, file):
    match = re.search(pattern, contents, re.MULTILINE)
    if match is None:
        raise SystemExit(f"Missing evidence in {file}: {pattern}")
    return match


def main():
    parser = argparse.ArgumentParser(description="Read cold launch, full display, and simulated click latency.")
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()

    print("sample\tinitial_display_ms\tfull_display_ms\tready_on_click\tcontent_action_ms")
    for mode in ("eager", "deferred"):
        for sample in range(1, 4):
            sample_id = f"{mode}-{sample}"
            command = args.directory / f"{sample_id}.am.txt"
            log = args.directory / f"{sample_id}.log"
            start = first_match(r"^TotalTime:\s+(\d+)", command.read_text(), command).group(1)
            events = log.read_text()
            fully_drawn = first_match(
                r"Fully drawn .+?: \+(?:(\d+)s)?(\d+)ms", events, log
            )
            full = int(fully_drawn.group(1) or 0) * 1000 + int(fully_drawn.group(2))
            ready = first_match(r"event=click ready=(true|false)", events, log).group(1)
            action = first_match(r"event=action_completed latency_ms=(\d+)", events, log).group(1)
            print(sample_id, start, full, ready, action, sep="\t")


if __name__ == "__main__":
    main()
