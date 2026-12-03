import csv
from pathlib import Path
import sys


def read(path):
    return [dict(part.split("=", 1) for part in line.split()) for line in path.read_text().splitlines()]


out = Path(sys.argv[1])
assert [row["event"] for row in read(out / "denied.app.log")] == ["permission_denied"]
granted = read(out / "granted.app.log")
assert [row["event"] for row in granted[:5]] == [
    "open_request", "opened", "configure_request", "configured", "submit"
], granted
assert len(granted) == 14, granted
start = {row["tag"]: row for row in granted if row["event"] == "started"}
result = {row["tag"]: row for row in granted if row["event"] == "result"}
images = {row["sensor_ns"]: row for row in granted if row["event"] == "image"}
assert set(start) == set(result) == {"1", "2", "3"} and len(images) == 3, granted
print("tag\tframe\tsensor_ns\twidth\theight")
for tag, row in sorted(result.items()):
    assert row["frame"] == start[tag]["frame"] and row["sensor_ns"] == start[tag]["sensor_ns"]
    image = images[row["sensor_ns"]]
    print(tag, row["frame"], row["sensor_ns"], image["width"], image["height"], sep="\t")

assert "dev.learninglab.framework" in (out / "camera-open.txt").read_text()
with (out / "trace.csv").open() as raw:
    trace = list(csv.DictReader(raw))
assert {row["name"] for row in trace if row["name"].startswith("CameraLab/")} == {
    "CameraLab/open", "CameraLab/configure", "CameraLab/submit", "CameraLab/image"
}, trace
camera_pid, = {row["pid"] for row in trace if row["process_name"].endswith("cameraserver")}
probe_pid, = {row["pid"] for row in trace if row["name"] == "CameraLab/open"}
with (out / "binder.csv").open() as raw:
    binder = list(csv.DictReader(raw))
assert any(
    row["client_pid"] == probe_pid and row["server_pid"] == camera_pid and row["is_sync"] == "1"
    for row in binder
), binder
