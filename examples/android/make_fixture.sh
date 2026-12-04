#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p src/main/assets
ffmpeg -hide_banner -loglevel error -y \
  -f lavfi -i 'color=c=black:s=320x240:r=30:d=2' \
  -vf "drawbox=x=0:y=0:w=160:h=120:c=0xc82828:t=fill,drawbox=x=160:y=0:w=160:h=120:c=0x28c828:t=fill,drawbox=x=0:y=120:w=160:h=120:c=0x2828c8:t=fill,drawbox=x=160:y=120:w=160:h=120:c=0xc8c828:t=fill,drawbox=x=144:y=104:w=32:h=32:c=white:t=fill:enable='gte(t,0.5)*lt(t,0.7)'" \
  -an -c:v libx264 -threads 1 -preset medium -crf 18 -bf 0 -g 30 \
  -pix_fmt yuv420p -colorspace bt709 -color_primaries bt709 -color_trc bt709 -color_range tv \
  -movflags +faststart src/main/assets/orientation-test.mp4
ffprobe -v error -select_streams v:0 \
  -show_entries stream=codec_name,width,height,color_space,color_range,r_frame_rate,nb_frames \
  -of compact src/main/assets/orientation-test.mp4
