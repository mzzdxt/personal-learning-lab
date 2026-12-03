#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/05-frame-timeline}"
trace_processor="${TRACE_PROCESSOR:-trace_processor}"
app=dev.learninglab.performance
run_id="ScrollLab-$(date +%s)-$$"
mkdir -p "$output_dir"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null
size=$(adb shell wm size | tr -d '\r' | awk '{size=$NF} END {print size}')
width=${size%x*}
height=${size#*x}
[[ "$width" =~ ^[0-9]+$ && "$height" =~ ^[0-9]+$ ]]
printf '%s\n' "$size" > "$output_dir/screen-size.txt"

for mode in compose_inline compose_prepared recycler; do
    token="$run_id-$mode"
    adb shell am force-stop "$app"
    adb shell am start -W -n "$app/.ScrollProbeActivity" --es scroll_mode "$mode" \
        --es scroll_token "$token" > "$output_dir/$mode.am.txt"
    for (( attempt = 0; attempt < 30; attempt++ )); do
        adb logcat -d -v raw -s ScrollLab:I |
            awk -v token="token=$token " 'index($0, token) == 1' > "$output_dir/$mode.ready.txt"
        if [[ -s "$output_dir/$mode.ready.txt" ]]; then
            break
        fi
        sleep 0.25
    done
    grep -q 'ready rows=120' "$output_dir/$mode.ready.txt"
    sleep 2

    remote_trace="/data/misc/perfetto-traces/$token.perfetto-trace"
    adb shell perfetto --background-wait --txt -c - -o "$remote_trace" \
        < "$lab_dir/frame-timeline.pbtxt" > "$output_dir/$mode.perfetto.log"
    trace_ready_at=$((SECONDS + 13))
    for gesture in 1 2 3 4; do
        adb shell input swipe "$((width / 2))" "$((height * 3 / 4))" \
            "$((width / 2))" "$((height / 4))" 350
        sleep 0.2
    done
    remaining=$((trace_ready_at - SECONDS))
    if (( remaining > 0 )); then sleep "$remaining"; fi
    adb pull "$remote_trace" "$output_dir/$mode.perfetto-trace" >/dev/null
    adb shell rm "$remote_trace"
    for query in frames stages display-link; do
        "$trace_processor" --no-agent query "$output_dir/$mode.perfetto-trace" \
            --query-file "$lab_dir/$query.sql" > "$output_dir/$mode.$query.csv"
    done
done
python3 "$lab_dir/summarize.py" "$output_dir" | tee "$output_dir/summary.tsv"
