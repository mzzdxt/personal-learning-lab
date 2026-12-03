#!/usr/bin/env python3
import argparse
import json
import statistics
from pathlib import Path


def selected_metrics(benchmark):
    if benchmark["name"].endswith("coldStartup"):
        for name in ("timeToInitialDisplayMs", "timeToFullDisplayMs"):
            metric = benchmark["metrics"].get(name)
            if metric:
                yield name, metric["runs"], metric
    elif benchmark["name"].endswith("scrollFeed"):
        metrics = benchmark["sampledMetrics"]
        for name in ("frameDurationCpuMs", "frameOverrunMs"):
            metric = metrics.get(name)
            if metric:
                values = [sample for iteration in metric["runs"] for sample in iteration]
                yield name, values, metric


def main():
    parser = argparse.ArgumentParser(description="Summarize the feed benchmark's measured samples.")
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()
    reports = sorted(args.directory.rglob("*-benchmarkData.json"))
    if not reports:
        parser.error(f"No Macrobenchmark JSON reports under {args.directory}")

    for report in reports:
        payload = json.loads(report.read_text())
        for benchmark in payload["benchmarks"]:
            for name, values, metric in selected_metrics(benchmark):
                if not values:
                    parser.error(f"No samples for {benchmark['name']} / {name}")
                tail = f", p90={metric['P90']:.2f}" if 'P90' in metric else ""
                print(
                    f"{benchmark['name']} {name}: count={len(values)}, "
                    f"min={min(values):.2f}, median={statistics.median(values):.2f}, "
                    f"max={max(values):.2f}{tail}"
                )


if __name__ == "__main__":
    main()
