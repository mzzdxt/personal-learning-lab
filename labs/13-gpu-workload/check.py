import csv
from math import ceil
from pathlib import Path
from statistics import median
import sys


def nearest_p95(values):
    return sorted(values)[ceil(len(values) * .95) - 1]


out = Path(sys.argv[1])
checksums = set()
dimensions = set()
print("mode\tpasses\tframes\tsubmit_p50_ms\tfence_p50_ms\tfence_p95_ms\tegl_swaps\tswap_interval_p95_ms\tframe_timeline_surfaces\tgpu_render_stages")
for mode, passes in (("overdraw", 9), ("single", 1)):
    lines = (out / f"{mode}.app.log").read_text().splitlines()
    assert lines and "renderer=" in lines[0] and "done=true" in lines[-1], lines
    frame_rows = [dict(item.split("=", 1) for item in row.split()) for row in lines[1:-1]]
    assert [int(row["frame"]) for row in frame_rows] == list(range(1, 61)), frame_rows
    assert all(int(row["passes"]) == passes for row in frame_rows), frame_rows
    dimensions.update((row["width"], row["height"]) for row in frame_rows)
    checksums.add(lines[-1].split("framebuffer_crc=")[-1])
    steady = frame_rows[10:]
    submit = [int(row["submit_ns"]) / 1e6 for row in steady]
    fence = [int(row["fence_ns"]) / 1e6 for row in steady]
    with (out / f"{mode}.trace.csv").open() as raw:
        metrics = list(csv.DictReader(raw))
    assert {row["dimension"] for row in metrics if row["metric"] == "slice_count"} == {
        "GpuLab/submit", "GpuLab/fence",
    }, metrics
    surface_frames = sum(int(row["value"]) for row in metrics if row["metric"] == "surface_frame_count")
    swap_count, = [int(row["value"]) for row in metrics if row["metric"] == "swap_count"]
    swap_p95, = [row["value"] for row in metrics if row["metric"] == "swap_interval_p95_ms"]
    assert swap_count >= 60 and float(swap_p95) > 0, metrics
    gpu_count, = [int(row["value"]) for row in metrics if row["metric"] == "gpu_render_stage_count"]
    print(mode, passes, len(steady), round(median(submit), 3), round(median(fence), 3),
          round(nearest_p95(fence), 3), swap_count, swap_p95, surface_frames, gpu_count, sep="\t")
assert len(checksums) == 1 and dimensions == {("512", "512")}, (checksums, dimensions)
