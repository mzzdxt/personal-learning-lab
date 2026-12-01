#!/usr/bin/env bash
set -euo pipefail

lab_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
out_dir="$lab_dir/out"
mkdir -p "$out_dir"
pcm="$out_dir/tone.pcm"

ffmpeg -hide_banner -loglevel error -y \
    -f lavfi -i 'sine=frequency=880:sample_rate=48000:duration=3' \
    -c:a pcm_s16le -f s16le "$pcm"

for rate in 48000 24000; do
    wave="$out_dir/tone-as-$rate.wav"
    ffmpeg -hide_banner -loglevel error -y -f s16le -ar "$rate" -ac 1 -i "$pcm" \
        -c:a copy "$wave"
    ffprobe -v error -select_streams a:0 -show_entries stream=sample_rate,channels,duration \
        -of default=noprint_wrappers=1 "$wave"
done

python3 - "$pcm" <<'PYTHON'
from pathlib import Path
from struct import iter_unpack
from sys import argv
import wave

pcm = Path(argv[1])
raw = pcm.read_bytes()
samples = [sample for (sample,) in iter_unpack("<h", raw)]
assert len(samples) == 144_000
positive_crossings = sum(left <= 0 < right for left, right in zip(samples, samples[1:]))
for rate in (48_000, 24_000):
    with wave.open(str(pcm.with_name(f"tone-as-{rate}.wav")), "rb") as clip:
        assert clip.getframerate() == rate
        assert clip.readframes(clip.getnframes()) == raw
    elapsed = len(samples) / rate
    print(f"{rate} Hz: {len(raw)} bytes, {len(samples)} samples, {elapsed:.3f} s, "
          f"estimated tone {positive_crossings / elapsed:.1f} Hz")
PYTHON
