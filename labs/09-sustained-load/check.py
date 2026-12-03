import csv
import math
from pathlib import Path
import sys


def fields(line):
    return dict(item.split("=", 1) for item in line.split())


out = Path(sys.argv[1])
print("mode\tworkers\twindow\telapsed_ms\tframes\tp95_ms\tbatches_per_sec\tthermal_status\theadroom")
for mode in ("bounded", "saturated"):
    rows = [fields(line) for line in (out / f"{mode}.app.log").read_text().splitlines()]
    samples = [row for row in rows if "window" in row]
    assert rows[0]["mode"] == mode and rows[-1]["done"] == "true", rows
    assert [int(row["window"]) for row in samples] == [1, 2, 3, 4], rows
    for row in samples:
        elapsed = int(row["elapsed_ms"])
        assert elapsed >= 10000 and int(row["frames"]) > 0 and int(row["batches"]) > 0, row
        headroom = float(row["headroom"])
        print(
            mode, rows[0]["workers"], row["window"], elapsed, row["frames"],
            row["frame_interval_p95_ms"], round(int(row["batches"]) * 1000 / elapsed),
            row["thermal_status"], "unavailable" if math.isnan(headroom) else headroom, sep="\t",
        )

    with (out / f"{mode}.trace.csv").open() as raw:
        metrics = list(csv.DictReader(raw))
    assert any(row["metric"] == "main_state_ms" and row["category"] == "Running" for row in metrics), metrics
    assert any(row["metric"] == "app_frame_count" for row in metrics), metrics
