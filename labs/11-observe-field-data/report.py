import argparse
from collections import defaultdict
import csv
from math import ceil
import sys


def load(path):
    seen = {}
    with open(path, newline="") as source:
        for row in csv.DictReader(source, delimiter="\t"):
            identity = row["id"]
            previous = seen.setdefault(identity, row)
            if previous != row:
                raise ValueError(f"Conflicting deliveries for event ID {identity!r}")
    return list(seen.values())


def summarize(group, minimum, coverage_floor):
    observed = sorted(value for value in group if value is not None)
    coverage = len(observed) / len(group)
    if len(observed) < minimum:
        status = "insufficient_count"
    elif coverage < coverage_floor:
        status = "insufficient_coverage"
    else:
        status = "ok"

    def percentile(q):
        return observed[ceil(q * len(observed)) - 1] if status == "ok" else ""

    return len(group), len(observed), f"{coverage:.3f}", percentile(.50), percentile(.95), status


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("events")
    parser.add_argument("--minimum", type=int, default=30)
    parser.add_argument("--coverage", type=float, default=.9)
    args = parser.parse_args()
    if args.minimum <= 0 or not 0 < args.coverage <= 1:
        parser.error("Expected minimum > 0 and coverage in (0, 1]")

    data = defaultdict(list)
    for row in load(args.events):
        if row["eligible"] == "0":
            continue
        if row["eligible"] != "1":
            raise ValueError("eligible must be 0 or 1")
        value = int(row["duration_ms"]) if row["duration_ms"] else None
        if value is not None and value < 0:
            raise ValueError("duration_ms must be nonnegative")
        data[row["version"], row["device"], row["scenario"]].append(value)
        data[row["version"], "*", row["scenario"]].append(value)

    writer = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
    writer.writerow(("version", "device", "scenario", "eligible", "measured", "coverage", "p50_ms", "p95_ms", "status"))
    for key, group in sorted(data.items()):
        writer.writerow((*key, *summarize(group, args.minimum, args.coverage)))


if __name__ == "__main__":
    main()
