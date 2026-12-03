import csv
from pathlib import Path
import re
import sys


out = Path(sys.argv[1])
digests = set()
apks = set()
print("mode\tttid_ms\ttrace_startup_ms\tdecode_calls\tsnapshot_ms\tdecode_ms\trunning_ms")
for mode, expected in zip(("baseline", "regressed", "fixed"), (1, 120, 1)):
    launch = (out / f"{mode}.launch.txt").read_text()
    assert re.search(r"^LaunchState: COLD", launch, re.MULTILINE), launch
    ttid = re.search(r"^TotalTime: (\d+)", launch, re.MULTILINE)[1]
    values = dict(value.split("=", 1) for value in (out / f"{mode}.app.log").read_text().split())
    assert values["mode"] == mode and int(values["rows"]) == 240, values
    digests.add(values["digest"])
    apks.add((out / f"{mode}.apk.sha256").read_text().strip())
    with (out / f"{mode}.trace.csv").open() as raw:
        rows = {(row["metric"], row["dimension"]): float(row["value"]) for row in csv.DictReader(raw)}
    calls = int(rows["decode_count", "snapshot"])
    assert calls == expected and rows["app_frames", "snapshot_upid"] > 0, rows
    snapshot, = [value for (metric, _), value in rows.items() if metric == "snapshot_ms"]
    decode = rows["decode_ms", "snapshot"]
    running = rows["state_ms", "Running"]
    assert 0 < decode <= snapshot and 0 < running <= snapshot, rows
    print(mode, ttid, rows["startup", "cold"], calls, snapshot, decode, running, sep="\t")
assert len(digests) == 1 and len(apks) == 3
