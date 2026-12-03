import csv
from pathlib import Path
import re
import statistics
import sys


out = Path(sys.argv[1])
modes = ("baseline", "regressed", "fixed", "regressed", "fixed", "baseline", "fixed", "baseline", "regressed")
timings = {mode: [] for mode in modes}
hashes = set()
print("sample\tmode\tinitial_display_ms\tremote_reads\tcontent_hash")
for sample, mode in enumerate(modes, 1):
    prefix = out / f"{sample}-{mode}"
    launch = prefix.with_suffix(".launch.txt").read_text()
    app = prefix.with_suffix(".app.log").read_text()
    assert "LaunchState: COLD" in launch, launch
    match = re.search(r"^TotalTime: (\d+)", launch, re.MULTILINE)
    assert match, launch
    total = int(match[1])
    server_pids = re.findall(r"server_pid=(\d+)", app)
    expected = 2 if mode == "regressed" else 1
    assert len(server_pids) == expected and len(set(server_pids)) == 1, app
    content_hash = re.findall(r"first_content=true hash=(-?\d+)", app)
    assert len(content_hash) == 1 and "failure=" not in app, app
    hashes.add(content_hash[0])
    timings[mode].append(total)
    print(sample, mode, total, len(server_pids), content_hash[0], sep="\t")
    if sample > 3:
        continue

    with prefix.with_suffix(".trace.csv").open() as trace:
        rows = list(csv.DictReader(trace))
    markers = [row for row in rows if row["kind"] == "marker"]
    client = [row for row in markers if row["name"].startswith("CatalogStartup/client/")]
    server = [row for row in rows if row["kind"] == "binder"]
    assert len(client) == len(server) == expected, markers
    for caller, remote in zip(client, server):
        assert caller["name"] == remote["name"], (caller, remote)
        assert caller["pid"] == caller["tid"] and remote["pid"] != caller["pid"], (caller, remote)
        assert remote["pid"] == server_pids[0] and remote["tid"] != remote["pid"], remote
        assert float(caller["boot_ms"]) < float(remote["boot_ms"]), (caller, remote)
        assert float(remote["boot_ms"]) + float(remote["duration_ms"]) <= (
            float(caller["boot_ms"]) + float(caller["duration_ms"]) + .002
        ), (caller, remote)
    predraw, = [row for row in markers if row["name"] == "CatalogStartup/firstContentPreDraw"]
    assert all(float(row["boot_ms"]) + float(row["duration_ms"]) < float(predraw["boot_ms"])
               for row in client), rows
    assert any(row["kind"] == "startup" and row["name"] == "cold" for row in rows), rows
    assert any(row["kind"] == "frame" for row in rows), rows

assert len(hashes) == 1, hashes
for mode, samples in timings.items():
    print(f"{mode} median={statistics.median(samples)} ms", file=sys.stderr)
