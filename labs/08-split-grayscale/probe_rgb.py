"""Measure color span on either side of the frame, away from the split."""

import argparse
from pathlib import Path
from subprocess import check_output

WIDTH = 320
HEIGHT = 180
COLOR_SPAN = 16


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", type=Path)
    parser.add_argument("--crop", help="FFmpeg crop expression width:height:x:y for a screen capture")
    parser.add_argument("--expect-split", action="store_true")
    args = parser.parse_args()

    filters = [f"scale={WIDTH}:{HEIGHT}", "format=rgb24"]
    if args.crop:
        filters.insert(0, f"crop={args.crop}")
    frame = check_output([
        "ffmpeg", "-v", "error", "-i", str(args.input), "-map", "0:v:0", "-vf", ",".join(filters),
        "-frames:v", "1", "-f", "rawvideo", "-",
    ])
    assert len(frame) == WIDTH * HEIGHT * 3

    def chroma_summary(x_min, x_max):
        spans = []
        for y in range(HEIGHT // 10, HEIGHT * 9 // 10):
            for x in range(x_min, x_max):
                i = (y * WIDTH + x) * 3
                rgb = frame[i:i + 3]
                spans.append(max(rgb) - min(rgb))
        fraction = sum(span > COLOR_SPAN for span in spans) / len(spans)
        return fraction, sum(spans) / len(spans)

    left = chroma_summary(WIDTH // 10, WIDTH * 4 // 10)
    right = chroma_summary(WIDTH * 6 // 10, WIDTH * 9 // 10)
    for label, (colored, mean) in [("left", left), ("right", right)]:
        print(f"{label}: colored={colored:.2%} mean_rgb_span={mean:.2f}")
    if args.expect_split:
        assert left[0] > 0.5, "the fixture should retain color on the left"
        assert right[0] < 0.03, "the right side should be nearly gray"


if __name__ == "__main__":
    main()
