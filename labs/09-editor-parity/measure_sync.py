"""Measure flash and tone onset timestamps in the lab's synthetic videos."""

import argparse
import json
from pathlib import Path
import re
from subprocess import DEVNULL, PIPE, check_output, run

WIDTH = 24
HEIGHT = 24
PIXELS = WIDTH * HEIGHT
FLASH_THRESHOLD = 246


def flashes(file):
    report = check_output([
        "ffprobe", "-v", "error", "-select_streams", "v:0", "-show_frames",
        "-show_entries", "frame=best_effort_timestamp_time", "-of", "json", str(file),
    ])
    times = [float(frame["best_effort_timestamp_time"]) for frame in json.loads(report)["frames"]]
    samples = check_output([
        "ffmpeg", "-v", "error", "-i", str(file), "-map", "0:v:0", "-an",
        "-vf", f"crop={WIDTH}:{HEIGHT}:132:72,format=gray", "-fps_mode", "passthrough", "-f", "rawvideo", "-",
    ])
    assert len(samples) == len(times) * PIXELS, "frame timestamps and decoded frames disagree"

    onsets = []
    was_white = False
    for index, timestamp in enumerate(times):
        patch = samples[index * PIXELS:(index + 1) * PIXELS]
        white = sum(pixel >= FLASH_THRESHOLD for pixel in patch) >= PIXELS * 0.95
        if white and not was_white:
            onsets.append(timestamp)
        was_white = white
    return onsets, times


def tones(file):
    result = run([
        "ffmpeg", "-hide_banner", "-nostats", "-copyts", "-i", str(file), "-map", "0:a:0", "-vn",
        "-af", "silencedetect=noise=-30dB:d=0.2", "-f", "null", "-",
    ], stdout=DEVNULL, stderr=PIPE, text=True, check=True)
    onsets = []
    candidate = None
    for action, timestamp in re.findall(r"silence_(start|end): (-?\d+(?:\.\d+)?)", result.stderr):
        timestamp = float(timestamp)
        if action == "end":
            candidate = timestamp
        elif candidate is not None:
            if 0.04 <= timestamp - candidate <= 0.16:
                onsets.append(candidate)
            candidate = None
    return onsets


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("files", nargs="+", type=Path)
    args = parser.parse_args()
    for file in args.files:
        video, times = flashes(file)
        audio = tones(file)
        if not video or len(video) != len(audio):
            raise SystemExit(f"{file.name}: cannot pair markers; flashes={video} tones={audio}")
        print(f"{file.name}: frames={len(times)} first_pts_s={times[0]:.6f} last_pts_s={times[-1]:.6f}")
        for flash, tone in zip(video, audio):
            print(f"  flash_s={flash:.6f} tone_s={tone:.6f} audio_minus_video_ms={(tone - flash)*1000:+.2f}")


if __name__ == "__main__":
    main()
