#!/usr/bin/env bash
set -euo pipefail

lab_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
out_dir="$lab_dir/out"
mkdir -p "$out_dir"

# White rectangle and tone start together at 1, 2, 3, 4 and 5 seconds.
ffmpeg -hide_banner -loglevel error -y \
    -f lavfi -i 'testsrc2=size=320x180:rate=30:duration=6' \
    -f lavfi -i "aevalsrc=0.25*sin(2*PI*880*t)*gte(t\,1)*lt(mod(t\,1)\,0.1):sample_rate=48000:duration=6" \
    -vf "drawbox=x=120:y=50:w=80:h=80:color=white:t=fill:enable='gte(t,1)*lt(mod(t,1),0.1)'" \
    -c:v libx264 -pix_fmt yuv420p -g 30 -bf 2 -b_strategy 0 -sc_threshold 0 \
    -c:a aac -b:a 96k -movflags +faststart "$out_dir/flash-tone.mp4"

ffmpeg -hide_banner -loglevel error -y -i "$out_dir/flash-tone.mp4" \
    -map 0:v:0 -c:v copy -movflags +faststart "$out_dir/video-only.mp4"

for name in flash-tone video-only; do
    ffprobe -v error -show_format -show_streams -of json "$out_dir/$name.mp4" \
        > "$out_dir/$name.streams.json"
    ffmpeg -hide_banner -loglevel error -y -i "$out_dir/$name.mp4" \
        -map 0:v:0 -c:v copy -f framehash "$out_dir/$name.video.framehash"
done

ffprobe -v error -select_streams v:0 -show_packets \
    -show_entries packet=pts_time,dts_time,flags -of csv=p=1 \
    "$out_dir/flash-tone.mp4" > "$out_dir/flash-tone.video-packets.csv"

printf '实验输出位于 %s\n' "$out_dir"
