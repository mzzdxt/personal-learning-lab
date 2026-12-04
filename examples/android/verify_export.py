"""核对固定视频素材的颜色、方向、时间轴和中间闪白标记。需要 FFmpeg 与 ffprobe。"""

import argparse
import json
from pathlib import Path
import subprocess


W, H = 320, 240
PIXELS = [(80, 60), (240, 60), (80, 180), (240, 180)]


def run(*args):
    return subprocess.check_output(args)


def probe(path):
    data = json.loads(run(
        "ffprobe", "-v", "error", "-select_streams", "v:0", "-show_frames",
        "-show_entries", "frame=best_effort_timestamp_time:stream=width,height,color_space,color_range",
        "-of", "json", str(path),
    ))
    stream, = data["streams"]
    pts = [float(frame["best_effort_timestamp_time"]) for frame in data["frames"]]
    if (stream["width"], stream["height"]) != (W, H):
        raise ValueError(f"{path}: 预期 {W}×{H}，得到 {stream}")
    if len(pts) != 60 or any(a >= b for a, b in zip(pts, pts[1:])):
        raise ValueError(f"{path}: 预期 60 帧且时间戳递增，得到 {len(pts)} 帧")
    return stream, pts


def rgb_frame(path, seconds):
    data = run(
        "ffmpeg", "-v", "error", "-i", str(path), "-ss", str(seconds), "-frames:v", "1",
        "-an", "-f", "rawvideo", "-pix_fmt", "rgb24", "-threads", "1", "pipe:1",
    )
    if len(data) != W * H * 3:
        raise ValueError(f"{path}: {seconds}s 无完整像素")
    return data


def pixel(frame, pos):
    x, y = pos
    start = (y * W + x) * 3
    return tuple(frame[start:start + 3])


def max_difference(actual, expected):
    return max(abs(a - b) for a, b in zip(actual, expected))


def luma(rgb):
    total = round(sum(channel * weight for channel, weight in zip(rgb, (0.2126, 0.7152, 0.0722))))
    return (total, total, total)


def check(source, export, effect):
    src_info, pts = probe(source)
    exp_info, exp_pts = probe(export)
    timestamp_error = max(abs((a - pts[0]) - (b - exp_pts[0])) for a, b in zip(pts, exp_pts))
    if abs(exp_pts[0]) > 0.003 or timestamp_error > 0.003:
        raise ValueError(f"预期零起点和逐帧 3 ms 容差，得到 {exp_pts[0]:.6f}s / {timestamp_error:.6f}s")

    source_frame, output_frame = rgb_frame(source, 0), rgb_frame(export, 0)
    src_palette = [pixel(source_frame, pos) for pos in PIXELS]
    out_palette = [pixel(output_frame, pos) for pos in PIXELS]
    expected = [luma(rgb) if effect == "gray" else rgb for rgb in src_palette]
    residual = max(max_difference(a, b) for a, b in zip(out_palette, expected))
    if residual > 28:
        raise ValueError(f"四象限存在方向或颜色偏差: expected={expected}, actual={out_palette}")
    if effect == "gray" and max(max(rgb) - min(rgb) for rgb in out_palette) > 8:
        raise ValueError(f"灰度导出仍含明显色彩: {out_palette}")
    marker = pixel(rgb_frame(export, 0.6), (W // 2, H // 2))
    if min(marker) < 210:
        raise ValueError(f"0.6s 的闪白标记丢失: {marker}")
    print(f"PASS: frames=60 max_pts_error_ms={timestamp_error * 1000:.3f} max_rgb_error={residual}")
    print(f"TL/TR/BL/BR={out_palette}; flash@0.6s={marker}")
    print(f"color metadata: source={src_info} export={exp_info}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("export", type=Path)
    parser.add_argument("--effect", required=True, choices=("copy", "gray", "blur"))
    args = parser.parse_args()
    try:
        check(args.source, args.export, args.effect)
    except (ValueError, KeyError, subprocess.CalledProcessError) as failure:
        parser.exit(1, f"FAIL: {failure}\n")
