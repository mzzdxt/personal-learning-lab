#!/usr/bin/env bash
set -euo pipefail

lab_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
out_dir="$lab_dir/out"
mkdir -p "$out_dir"
"$lab_dir/../01-inspect-mp4/run.sh"
clip="$lab_dir/../01-inspect-mp4/out/flash-tone.mp4"

ffprobe -v error -select_streams v:0 -show_packets \
    -show_entries packet=pts_time,dts_time,size,flags -of json "$clip" > "$out_dir/packets.json"
ffprobe -v error -select_streams v:0 -show_frames \
    -show_entries frame=pts_time,pict_type -of json "$clip" > "$out_dir/frames.json"

python3 - "$out_dir" <<'PYTHON'
import json
from decimal import Decimal
from pathlib import Path
from sys import argv

out_dir = Path(argv[1])
packets = json.loads((out_dir / "packets.json").read_text())["packets"]
frames = json.loads((out_dir / "frames.json").read_text())["frames"]
input_pts = [Decimal(packet["pts_time"]) for packet in packets]
output_pts = [Decimal(frame["pts_time"]) for frame in frames]

assert len(input_pts) == len(output_pts) == 180
assert input_pts != output_pts
assert sorted(input_pts) == output_pts
assert any(frame["pict_type"] == "B" for frame in frames)

print("Packets / decoded frames:", len(packets), "/", len(frames))
print("First input PTS (seconds): ", " ".join(str(pts) for pts in input_pts[:8]))
print("First output PTS (seconds):", " ".join(str(pts) for pts in output_pts[:8]))
print("First output picture types:", " ".join(frame["pict_type"] for frame in frames[:8]))
print("First / last output PTS:", output_pts[0], "/", output_pts[-1])
PYTHON
