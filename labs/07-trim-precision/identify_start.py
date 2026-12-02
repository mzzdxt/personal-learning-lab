"""Match a trim's first decoded frame against the standard lab source."""

import argparse
from pathlib import Path
from subprocess import check_output

WIDTH = 80
HEIGHT = 45
PIXELS = WIDTH * HEIGHT


def grayscale_frames(file, count):
    return check_output([
        "ffmpeg", "-v", "error", "-i", str(file), "-map", "0:v:0", "-an",
        "-vf", f"scale={WIDTH}:{HEIGHT},format=gray", "-frames:v", str(count), "-f", "rawvideo", "-",
    ])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("outputs", nargs="+", type=Path)
    args = parser.parse_args()
    raw = grayscale_frames(args.source, 180)
    assert len(raw) == 180 * PIXELS, "use the 180-frame source from lab 01"
    originals = [raw[index:index + PIXELS] for index in range(0, len(raw), PIXELS)]
    for output in args.outputs:
        first = grayscale_frames(output, 1)
        assert len(first) == PIXELS, f"no decoded first frame in {output}"

        def error(index):
            return sum((left - right) ** 2 for left, right in zip(first, originals[index])) / PIXELS

        closest, alternate, *_ = sorted(range(len(originals)), key=error)
        print(f"{output.name}: source_frame={closest} source_pts_s={closest / 30:.6f} "
              f"mse={error(closest):.2f} next_mse={error(alternate):.2f}")


if __name__ == "__main__":
    main()
