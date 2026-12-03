import argparse
import csv
import json
from math import isfinite
from pathlib import Path
from statistics import median
import sys


def read(path):
    with path.open() as source:
        rows = list(csv.DictReader(source, delimiter="\t"))
    if len(rows) != 5 or {row["sample"] for row in rows} != set("12345"):
        raise ValueError(f"{path.name} requires five unique measurements")
    fields = ("round", "mode", "fingerprint", "filter", "apk_sha256", "rows", "digest")
    if any(len({row[field] for row in rows}) != 1 for field in fields):
        raise ValueError(f"{path.name} has inconsistent measurement metadata")
    if any(int(row["ttid_ms"]) <= 0 or int(row["snapshot_ns"]) <= 0 for row in rows):
        raise ValueError(f"{path.name} has an invalid duration")
    result = {field: rows[0][field] for field in fields}
    return dict(
        result, ttid_median_ms=median(int(row["ttid_ms"]) for row in rows),
        snapshot_median_ms=round(median(int(row["snapshot_ns"]) / 1e6 for row in rows), 3),
    )


def compare(references, candidate, practical_delta):
    if len({item["round"] for item in [*references, candidate]}) != len(references) + 1:
        raise ValueError("Each round must have a unique ID")
    if any(item["mode"] != "baseline" for item in references):
        raise ValueError("Calibration requires baseline builds")
    if len({item["apk_sha256"] for item in references}) != 1:
        raise ValueError("Calibration rounds must use the same APK bytes")
    for field in ("fingerprint", "filter", "rows", "digest"):
        if len({item[field] for item in [*references, candidate]}) != 1:
            raise ValueError(f"Incompatible {field} across calibration and candidate")

    medians = [item["ttid_median_ms"] for item in references]
    center = median(medians)
    variation = max(medians) - min(medians)
    allowance = max(practical_delta, variation)
    limit = center + allowance
    return dict(
        status="fail" if candidate["ttid_median_ms"] > limit else "pass",
        baseline_rounds=medians, baseline_center_ms=center, round_range_ms=variation,
        allowed_increase_ms=allowance, limit_ms=limit, candidate=candidate,
    )


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--reference", nargs=3, required=True, type=Path)
    parser.add_argument("--candidate", required=True, type=Path)
    parser.add_argument("--practical-delta-ms", type=float, default=150)
    args = parser.parse_args()
    if not isfinite(args.practical_delta_ms) or args.practical_delta_ms <= 0:
        parser.error("Expected a positive minimum practical change")
    try:
        result = compare([read(path) for path in args.reference], read(args.candidate), args.practical_delta_ms)
    except (ValueError, KeyError, OSError) as error:
        print(json.dumps(dict(status="inconclusive", reason=str(error)), ensure_ascii=False))
        return 2
    print(json.dumps(result, indent=2))
    return int(result["status"] == "fail")


if __name__ == "__main__":
    sys.exit(main())
