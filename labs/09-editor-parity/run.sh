#!/usr/bin/env bash
set -euo pipefail

lab_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
out="$lab_dir/out"
mkdir -p "$out"
"$lab_dir/../01-inspect-mp4/run.sh"
source="$lab_dir/../01-inspect-mp4/out/flash-tone.mp4"

ffmpeg -v error -y -i "$source" -map 0:v:0 -map 0:a:0 \
    -c:v libx264 -preset veryfast -crf 16 -g 30 -bf 0 -sc_threshold 0 \
    -c:a copy -movflags +faststart "$out/flash-tone-no-b.mp4"
python3 "$lab_dir/measure_sync.py" "$source" "$out/flash-tone-no-b.mp4"
