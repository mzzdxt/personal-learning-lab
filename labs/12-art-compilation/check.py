#!/usr/bin/env python3
from pathlib import Path
import re
import sys


directory = Path(sys.argv[1])
print("sample\tfilter\tdexopt_size_bytes\tinitial_display_ms\twork_ms\twork_cpu_ms\tchecksum")
results = set()
for number, expected in enumerate(("verify", "speed", "speed", "verify", "verify", "speed"), 1):
    prefix = directory / str(number)
    compile_line = prefix.with_suffix(".compile.txt").read_text()
    status = prefix.with_suffix(".art.txt").read_text()
    match = re.search(r"actualCompilerFilter=([^,]+), status=PERFORMED.*?sizeBytes=(\d+)", compile_line)
    if not match or match.group(1) != expected or f"[status={expected}]" not in status:
        raise SystemExit(f"Unexpected actual filter in sample {number}")
    display = re.search(r"^TotalTime:\s+(\d+)", prefix.with_suffix(".launch.txt").read_text(), re.M)
    values = dict(field.split("=", 1) for field in prefix.with_suffix(".app.txt").read_text().split())
    results.add(values["checksum"])
    print(number, expected, match.group(2), display.group(1),
          f"{int(values['startup_work_ns']) / 1e6:.3f}", f"{int(values['cpu_ns']) / 1e6:.3f}",
          values["checksum"], sep="\t")
if len(results) != 1:
    raise SystemExit("Startup output changed between compiler filters")
for mode in ("verify", "speed"):
    if "ArtLab/prepare" not in (directory / f"{mode}.trace.csv").read_text():
        raise SystemExit(f"Missing trace annotation for {mode}")
