#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
out="${1:-$repo_dir/out/11-input-timeout}"
trace_processor="${TRACE_PROCESSOR:-trace_processor}"
app=dev.learninglab.framework
mkdir -p "$out"
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
adb shell getprop ro.build.fingerprint > "$out/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null
size=$(adb shell wm size | tr -d '\r' | awk '{size=$NF} END {print size}')
width=${size%x*}
height=${size#*x}
[[ "$width" =~ ^[0-9]+$ && "$height" =~ ^[0-9]+$ ]]

sample_logs() {
    adb logcat -d -v raw -s InputLab:I BinderLab:I |
        awk -v token="token=$token " 'index($0,token) == 1'
}

for scenario in execute runnable binder; do
    token="InputLab-$(date +%s)-$$-$scenario"
    trace="/data/misc/perfetto-traces/$token.perfetto-trace"
    adb shell am force-stop "$app"
    adb shell perfetto --background-wait --txt -c - -o "$trace" \
        < "$lab_dir/input-timeout.pbtxt" > "$out/$scenario.perfetto.log"
    ready=$((SECONDS + 21))
    adb shell am start -W -n "$app/.InputDelayActivity" --es input_mode "$scenario" --es input_token "$token" \
        > "$out/$scenario.launch.txt"
    for (( attempt = 0; attempt < 40; attempt++ )); do
        sample_logs > "$out/$scenario.log"
        if grep -q 'event=work_start' "$out/$scenario.log"; then break; fi
        sleep 0.1
    done
    pid=$(awk '/event=work_start/ {sub("pid=","",$3); print $3}' "$out/$scenario.log")
    [[ "$pid" =~ ^[0-9]+$ ]]
    adb shell input tap "$((width / 2))" "$((height / 2))" > "$out/$scenario.tap.txt" 2>&1 || true
    remaining=$((ready - SECONDS))
    if (( remaining > 0 )); then sleep "$remaining"; fi
    sample_logs > "$out/$scenario.log"
    adb logcat -b events -d -v brief -s am_anr:I |
        awk -v pkg="$app" -v pid="$pid" 'index($0,pkg) && index($0,"," pid ",") {print}' > "$out/$scenario.anr.txt"
    adb pull "$trace" "$out/$scenario.perfetto-trace" >/dev/null
    adb shell rm "$trace"
    for query in thread-states frame-gap; do
        "$trace_processor" --no-agent query "$out/$scenario.perfetto-trace" \
            --query-file "$lab_dir/$query.sql" > "$out/$scenario.$query.csv"
    done
done
python3 "$lab_dir/check.py" "$out" | tee "$out/summary.tsv"
