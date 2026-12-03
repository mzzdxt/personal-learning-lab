#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/07-input-anr}"
trace_processor="${TRACE_PROCESSOR:-trace_processor}"
app=dev.learninglab.performance
mkdir -p "$output_dir"
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
[[ $(adb shell getprop ro.build.type | tr -d '\r') == userdebug ]]
old_uid=$(adb shell id -u | tr -d '\r')
if [[ "$old_uid" != 0 ]]; then
    adb root
    trap 'adb unroot >/dev/null 2>&1 || true' EXIT
    adb wait-for-device
fi
[[ $(adb shell id -u | tr -d '\r') == 0 ]]
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null
size=$(adb shell wm size | tr -d '\r' | awk '{size=$NF} END {print size}')
width=${size%x*}
height=${size#*x}
[[ "$width" =~ ^[0-9]+$ && "$height" =~ ^[0-9]+$ ]]

events() {
    adb logcat -d -v raw -s FeedAnr:I | awk -v token="token=$token " 'index($0, token) == 1'
}

for scenario in lock binder worker; do
    token="AnrLab-$(date +%s)-$$-$scenario"
    adb shell am force-stop "$app"
    remote_trace="/data/misc/perfetto-traces/$token.perfetto-trace"
    adb shell perfetto --background-wait --txt -c - -o "$remote_trace" \
        < "$lab_dir/anr.pbtxt" > "$output_dir/$scenario.perfetto.log"
    trace_ready_at=$((SECONDS + 26))
    adb shell am start -W -n "$app/.AnrProbeActivity" --es anr_mode "$scenario" --es anr_token "$token" \
        > "$output_dir/$scenario.am.txt"
    for (( attempt = 0; attempt < 35; attempt++ )); do
        if events | awk '/event=blocking/ {found=1} END {exit !found}'; then break; fi
        sleep 0.2
    done
    pid=$(events | awk '/event=blocking/ {sub("pid=","",$3); print $3}')
    [[ "$pid" =~ ^[0-9]+$ ]]
    adb shell input tap "$((width / 2))" "$((height / 2))" > "$output_dir/$scenario.tap.txt" 2>&1 || true
    remaining=$((trace_ready_at - SECONDS))
    if (( remaining > 0 )); then sleep "$remaining"; fi
    adb pull "$remote_trace" "$output_dir/$scenario.perfetto-trace" >/dev/null
    adb shell rm "$remote_trace"
    "$trace_processor" --no-agent query "$output_dir/$scenario.perfetto-trace" \
        --query-file "$lab_dir/anr.sql" > "$output_dir/$scenario.states.csv"

    if [[ "$scenario" != lock ]]; then
        "$trace_processor" --no-agent query "$output_dir/$scenario.perfetto-trace" \
            --query-file "$lab_dir/binder-path.sql" > "$output_dir/$scenario.binder.csv"
    fi
    events > "$output_dir/$scenario.events.log"
    adb logcat -b events -d -v brief -s am_anr:I |
        awk -v app="$app" -v pid="$pid" 'index($0,app) && index($0,"," pid ",") {print}' \
        > "$output_dir/$scenario.system.log"
    if [[ "$scenario" == worker ]]; then
        [[ ! -s "$output_dir/$scenario.system.log" ]]
        continue
    fi
    grep -q 'Input dispatching timed out' "$output_dir/$scenario.system.log"
    found=false
    while IFS= read -r remote_dump; do
        adb exec-out cat "$remote_dump" > "$output_dir/$scenario.candidate.txt"
        if grep -Fq -- "----- pid $pid at " "$output_dir/$scenario.candidate.txt"; then
            mv "$output_dir/$scenario.candidate.txt" "$output_dir/$scenario.anr.txt"
            found=true
            break
        fi
    done < <(adb shell ls -t /data/anr/anr_\* | tr -d '\r')
    rm -f "$output_dir/$scenario.candidate.txt"
    [[ "$found" == true ]]
done
python3 "$lab_dir/check.py" "$output_dir"
