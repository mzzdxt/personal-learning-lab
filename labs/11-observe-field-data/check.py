import csv
from pathlib import Path
import sys


with Path(sys.argv[1]).open() as report:
    rows = {(row["version"], row["device"], row["scenario"]): row for row in csv.DictReader(report, delimiter="\t")}
cold_v1, cold_v2 = (rows[(version, "*", "cold")] for version in ("v1", "v2"))
assert int(cold_v2["p95_ms"]) < int(cold_v1["p95_ms"])
entry_v1, entry_v2 = (rows[(version, "entry", "cold")] for version in ("v1", "v2"))
assert (entry_v1["eligible"], entry_v1["measured"]) == ("500", "495")
assert (entry_v2["eligible"], entry_v2["measured"]) == ("42", "40")
assert int(entry_v2["p95_ms"]) - int(entry_v1["p95_ms"]) > 400
assert rows["v2", "entry", "warm"]["p95_ms"] == rows["v1", "entry", "warm"]["p95_ms"]
assert rows["v2", "rare", "cold"]["status"] == "insufficient_count"
assert rows["v1", "mid", "warm"]["status"] == "insufficient_coverage"
