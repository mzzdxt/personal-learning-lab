"""Compare the first images of a preview and an exported playback."""

import argparse
from pathlib import Path
from subprocess import check_output

WIDTH = 160
HEIGHT = 90


def load(path, crop):
    filters = [f"scale={WIDTH}:{HEIGHT}", "format=rgb24"]
    if crop:
        filters.insert(0, f"crop={crop}")
    frame = check_output([
        "ffmpeg", "-v", "error", "-i", str(path), "-map", "0:v:0", "-vf", ",".join(filters),
        "-frames:v", "1", "-f", "rawvideo", "-",
    ])
    assert len(frame) == WIDTH * HEIGHT * 3
    return frame


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("preview", type=Path)
    parser.add_argument("export", type=Path)
    parser.add_argument("--crop", help="FFmpeg crop width:height:x:y applied to both screen captures")
    args = parser.parse_args()
    preview = load(args.preview, args.crop)
    exported = load(args.export, args.crop)
    for label, start, end in [("left", 16, 64), ("right", 96, 144)]:
        diffs = []
        for row in range(9, 81):
            offset = row * WIDTH * 3
            lo, hi = offset + start * 3, offset + end * 3
            diffs.extend(abs(left - right) for left, right in zip(preview[lo:hi], exported[lo:hi]))
        print(f"{label}: mean_absolute_rgb={sum(diffs) / len(diffs):.2f} / 255")


if __name__ == "__main__":
    main()
