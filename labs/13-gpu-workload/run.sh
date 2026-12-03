#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
out="${1:-$repo_dir/out/13-gpu-workload}"
trace_processor="${TRACE_PROCESSOR:-trace_processor}"
app=dev.learninglab.performance
run_id="GpuLab-$(date +%s)-$$"
mkdir -p "$out"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$out/device.txt"
adb shell perfetto --query > "$out/data-sources.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

case "${GPU_FIRST:-overdraw}" in
    overdraw) modes=(overdraw single) ;;
    single) modes=(single overdraw) ;;
    *) echo "GPU_FIRST must be overdraw or single" >&2; exit 2 ;;
esac
for mode in "${modes[@]}"; do
    token="$run_id-$mode"
    trace="/data/misc/perfetto-traces/$token.perfetto-trace"
    adb shell am force-stop "$app"
    adb shell perfetto --background-wait --txt -c - -o "$trace" < "$lab_dir/gpu.pbtxt" > "$out/$mode.perfetto.log"
    ready=$((SECONDS + 22))
    adb shell am start -W -n "$app/.GpuPassActivity" --es gpu_token "$token" --es gpu_mode "$mode" > "$out/$mode.launch.txt"
    remaining=$((ready - SECONDS))
    if (( remaining > 0 )); then sleep "$remaining"; fi
    adb logcat -d -v raw -s GpuLab:I |
        awk -v token="token=$token " 'index($0,token) == 1' > "$out/$mode.app.log"
    adb pull "$trace" "$out/$mode.perfetto-trace" >/dev/null
    adb shell rm "$trace"
    "$trace_processor" --no-agent query "$out/$mode.perfetto-trace" --query-file "$lab_dir/gpu.sql" > "$out/$mode.trace.csv"
done
python3 "$lab_dir/check.py" "$out" | tee "$out/summary.tsv"
