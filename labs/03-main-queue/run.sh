#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/03-main-queue}"
app_id=dev.learninglab.framework
run_id="LooperLab-$(date +%s)-$$"
mkdir -p -- "$output_dir"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

for scenario in idle cpu binder; do
    token="$run_id-$scenario"
    remote_trace="/data/misc/perfetto-traces/$token.perfetto-trace"
    adb shell am force-stop "$app_id"
    adb shell perfetto --background-wait --txt -c - -o "$remote_trace" \
        < "$lab_dir/main-queue.pbtxt" > "$output_dir/$scenario.perfetto.log"
    trace_ready_at=$((SECONDS + 25))
    adb shell am start -W -n "$app_id/.LooperProbeActivity" --es looper_case "$scenario" \
        --es looper_token "$token" > "$output_dir/$scenario.am.txt"
    scenario_log="$output_dir/$scenario.log"
    for (( attempt = 0; attempt < 30; attempt++ )); do
        adb logcat -d -v raw -s LooperLab:I BinderLab:I |
            awk -v token="token=$token " 'index($0, token) == 1' > "$scenario_log"
        if grep -q "case=$scenario event=dispatch" "$scenario_log"; then
            break
        fi
        sleep 0.25
    done
    grep -q "case=$scenario event=dispatch" "$scenario_log"
    cat "$scenario_log"

    wait_seconds=$((trace_ready_at - SECONDS))
    if (( wait_seconds > 0 )); then
        sleep "$wait_seconds"
    fi
    adb pull "$remote_trace" "$output_dir/$scenario.perfetto-trace" >/dev/null
    adb shell rm "$remote_trace"
    test -s "$output_dir/$scenario.perfetto-trace"
done
