#!/usr/bin/env bash
set -euo pipefail

lab_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
out="$lab_dir/out"
playlist="$lab_dir/../05-hls-adaptation/out/low/index.m3u8"
mkdir -p "$out"
"$lab_dir/../05-hls-adaptation/run.sh"

ffmpeg -hide_banner -loglevel error -y -i "$playlist" -map 0 -c copy -movflags +faststart "$out/local-low.mp4"
for source in hls local; do
    input="$playlist"
    if [ "$source" = local ]; then input="$out/local-low.mp4"; fi
    ffmpeg -hide_banner -loglevel error -y -i "$input" -map 0:v:0 -frames:v 60 \
        -f framemd5 "$out/$source.framemd5"
done
python3 - "$out" <<'PYTHON'
from pathlib import Path
from sys import argv

root = Path(argv[1])
def hashes(source):
    text = (root / f"{source}.framemd5").read_text()
    return [line.rsplit(",", 1)[1].strip() for line in text.splitlines() if not line.startswith("#")]
assert len(hashes("hls")) == 60
assert hashes("hls") == hashes("local")
print("The first 60 decoded video frames match between the playlist and local MP4.")
PYTHON
