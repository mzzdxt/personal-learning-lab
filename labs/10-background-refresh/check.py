from collections import Counter
import json
from pathlib import Path
import re
import sys


def lock_lines(raw):
    return Counter(
        line.strip() for line in raw.splitlines()
        if " - ACQ *job" in line and "/.FeedRefreshJob (partial)" in line
    )


out = Path(sys.argv[1])
wire = [json.loads(row) for row in (out / "server.jsonl").read_text().splitlines()]
print("mode\tjobs_started\trequests\tpartial_lock_acquires\tbody_bytes\tfirst_item_delay_ms\tlast_item_delay_ms\tcompletion_ms")
for mode, expected in (("poll", 4), ("batch", 1)):
    rows = [
        dict(entry.split("=", 1) for entry in line.split())
        for line in (out / f"{mode}.app.log").read_text().splitlines()
    ]
    assert rows and int(rows[0]["scheduled"]) == expected, rows
    token = rows[0]["token"]
    base = int(rows[0]["base_ms"])
    events = Counter(row["event"] for row in rows[1:])
    assert events == {"start": expected, "complete": expected}, rows
    completed = [row for row in rows[1:] if row["event"] == "complete"]
    requests = [row for row in wire if row["token"] == token]
    assert len(requests) == expected, requests
    assert Counter(item for request in requests for item in request["ids"]) == dict.fromkeys("1234", 1)
    assert sum(request["body_bytes"] for request in requests) == sum(int(row["bytes"]) for row in completed) == 28
    before = (out / f"{mode}.screen-before.txt").read_text()
    after = (out / f"{mode}.screen-after.txt").read_text()
    for snapshot in (before, after):
        assert re.search(r"^\s+mWakefulness=(Asleep|Dozing)\s*$", snapshot, re.MULTILINE)
    acquired = sum((lock_lines(after) - lock_lines(before)).values())
    history = (out / f"{mode}.jobs.txt").read_text()
    for row in completed:
        assert re.search(rf"STOP: #\S+/{row['job']} .*\.FeedRefreshJob app called jobFinished", history), row
    delays = {
        item: int(row["at_ms"]) - base - 4000 - int(item) * 3000
        for row in completed for item in row["ids"].split(",")
    }
    assert set(delays) == set("1234") and min(delays.values()) >= 0, delays
    print(mode, expected, len(requests), acquired or "unavailable", 28, delays["1"], delays["4"], max(int(row["at_ms"]) for row in completed) - base, sep="\t")
