#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/02-read-a-system-trace}"
app_id=dev.learninglab.performance
run_id="FeedTrace-$(date +%s)-$$"
mkdir -p -- "$output_dir"

adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

for scenario in running blocked runnable; do
    token="$run_id-$scenario"
    remote_trace="/data/misc/perfetto-traces/$token.perfetto-trace"
    adb shell am force-stop "$app_id"
    adb shell perfetto --background-wait --txt -c - -o "$remote_trace" \
        < "$lab_dir/scheduler.pbtxt" > "$output_dir/$scenario.perfetto.log"
    adb shell am start -W -n "$app_id/.TraceProbeActivity" --es trace_case "$scenario" \
        --es trace_token "$token" > "$output_dir/$scenario.am.txt"
    adb shell pidof "$app_id" | tr -d '\r' > "$output_dir/$scenario.pid.txt"
    sleep 6
    adb pull "$remote_trace" "$output_dir/$scenario.perfetto-trace" >/dev/null
    adb shell rm "$remote_trace"
    adb logcat -d -v raw -s FeedTraceLab:I |
        awk -v token="token=$token " 'index($0, token) == 1' | tee "$output_dir/$scenario.log"
    grep -q "scenario=$scenario complete" "$output_dir/$scenario.log"
done
