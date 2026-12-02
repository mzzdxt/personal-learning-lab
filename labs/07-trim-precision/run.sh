#!/usr/bin/env bash
set -euo pipefail

lab_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
out="$lab_dir/out"
mkdir -p "$out"
"$lab_dir/../01-inspect-mp4/run.sh"
source="$lab_dir/../01-inspect-mp4/out/flash-tone.mp4"

python3 - "$source" "$out" <<'PYTHON'
from pathlib import Path
from subprocess import check_output, run
from sys import argv
from time import perf_counter

source, out = Path(argv[1]), Path(argv[2])
for name, start, duration, encoding in [
    ("sync", "2.0", "2.4", ["-c", "copy"]),
    ("exact", "2.4", "2.0", ["-c:v", "libx264", "-preset", "veryfast", "-crf", "18", "-c:a", "aac"]),
]:
    output = out / f"{name}.mp4"
    begin = perf_counter()
    run(["ffmpeg", "-v", "error", "-y", "-ss", start, "-i", str(source), "-t", duration,
         "-map", "0:v:0", "-map", "0:a:0", *encoding, str(output)], check=True)
    elapsed = (perf_counter() - begin) * 1000
    duration_s = check_output(["ffprobe", "-v", "error", "-show_entries", "format=duration",
                               "-of", "default=nw=1:nk=1", str(output)], text=True).strip()
    print(f"{name}: elapsed_ms={elapsed:.1f} bytes={output.stat().st_size} duration_s={duration_s}")
PYTHON
python3 "$lab_dir/identify_start.py" "$source" "$out/sync.mp4" "$out/exact.mp4"
