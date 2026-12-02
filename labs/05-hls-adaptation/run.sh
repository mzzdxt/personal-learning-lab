#!/usr/bin/env bash
set -euo pipefail

lab_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
out="$lab_dir/out"
mkdir -p "$out"
publication="$(mktemp -d "$out/.build.XXXXXX")"
trap 'rm -rf "$publication"' EXIT

ffmpeg -hide_banner -loglevel error -y \
    -f lavfi -i 'testsrc2=size=640x360:rate=30:duration=96' \
    -f lavfi -i 'sine=frequency=440:sample_rate=48000:duration=96' \
    -filter_complex '[0:v]split=3[vlow][vmid][high];[vlow]scale=256:144[low];[vmid]scale=480:270[mid]' \
    -map '[low]' -map 1:a -map '[mid]' -map 1:a -map '[high]' -map 1:a \
    -c:v libx264 -preset veryfast -pix_fmt yuv420p -g 60 -keyint_min 60 -sc_threshold 0 \
    -b:v:0 180k -maxrate:v:0 180k -bufsize:v:0 360k \
    -b:v:1 500k -maxrate:v:1 500k -bufsize:v:1 1000k \
    -b:v:2 1250k -maxrate:v:2 1250k -bufsize:v:2 2500k \
    -c:a aac -b:a 48k -hls_time 2 -hls_playlist_type vod -hls_flags independent_segments \
    -var_stream_map 'v:0,a:0,name:low v:1,a:1,name:mid v:2,a:2,name:high' \
    -master_pl_name master.m3u8 -hls_segment_filename "$publication/%v/segment-%03d.ts" \
    "$publication/%v/index.m3u8"

for name in low mid high; do
    mkdir -p "$out/$name"
    cp "$publication/$name/"*.ts "$publication/$name/index.m3u8" "$out/$name/"
done
cp "$publication/master.m3u8" "$out/master.m3u8"

python3 - "$out" <<'PYTHON'
from pathlib import Path
from sys import argv

out = Path(argv[1])
master = (out / "master.m3u8").read_text()
for name, resolution in [("low", "256x144"), ("mid", "480x270"), ("high", "640x360")]:
    index = (out / name / "index.m3u8").read_text()
    assert f"RESOLUTION={resolution}" in master and f"{name}/index.m3u8" in master
    segments = [row for row in index.splitlines() if row.endswith(".ts")]
    assert len(segments) == 48 and "#EXT-X-ENDLIST" in index
    lengths = [float(row.split(":", 1)[1].rstrip(",")) for row in index.splitlines() if row.startswith("#EXTINF:")]
    assert lengths == [2.0] * len(segments)
    size = sum((out / name / segment).stat().st_size for segment in segments)
    print(f"{name:4s} {resolution}: {len(segments)} × 2 s, MPEG-TS average {size * 8 / 96 / 1000:.0f} kb/s")
print(master, end="")
PYTHON
