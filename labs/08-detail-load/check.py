#!/usr/bin/env python3
from collections import Counter
import json
from pathlib import Path
from statistics import median
import sys


folder = Path(sys.argv[1])
requests = [json.loads(line) for line in (folder / "server.jsonl").read_text().splitlines()]
per_token = Counter(event["token"] for event in requests)
print("mode\tplan\tbytes\trequests\tdb_ms\thttp_ms\tparse_ms\tdata_ready_ms")
for mode in ("baseline", "network", "index", "stream", "cached"):
    samples = [
        dict(field.split("=", 1) for field in line.split())
        for line in (folder / f"{mode}.log").read_text().splitlines()
        if " sample=" in line
    ]
    if [int(sample["sample"]) for sample in samples] != list(range(5)):
        raise SystemExit(f"Expected five samples for {mode}")
    token, = {sample["token"] for sample in samples}
    plan, = {sample["plan"] for sample in samples}
    size, = {int(sample["bytes"]) for sample in samples}
    count = per_token[token]
    if count != (1 if mode == "cached" else 5) or ("details_by_id" in plan) != (mode == "index"):
        raise SystemExit(f"Incorrect cache or query state for {mode}")
    if any(event["delay_ms"] != (160 if mode == "network" else 20) or event["bytes"] != size
           for event in requests if event["token"] == token):
        raise SystemExit(f"Incorrect server fixture for {mode}")
    times = [median(int(sample[f"{phase}_ns"]) for sample in samples) / 1e6
             for phase in ("db", "net", "parse", "total")]
    print(mode, plan, size, count, *(f"{time:.3f}" for time in times), sep="\t")
