#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/10-render-to-display}"
trace_processor="${TRACE_PROCESSOR:-trace_processor}"
app=dev.learninglab.framework
mkdir -p "$output_dir"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

for mode in ordinary delayed; do
    slow=false
    if [[ "$mode" == delayed ]]; then slow=true; fi
    token="RenderLab-$(date +%s)-$$-$mode"
    remote_trace="/data/misc/perfetto-traces/$token.perfetto-trace"
    adb shell am force-stop "$app"
    adb shell perfetto --background-wait --txt -c - -o "$remote_trace" \
        < "$lab_dir/render.pbtxt" > "$output_dir/$mode.perfetto.log"
    trace_ready_at=$((SECONDS + 17))
    adb shell am start -W -n "$app/.RenderLabActivity" \
        --es render_token "$token" --ez render_slow "$slow" > "$output_dir/$mode.am.txt"
    remaining=$((trace_ready_at - SECONDS))
    if (( remaining > 0 )); then sleep "$remaining"; fi
    adb logcat -d -v raw -s RenderLab:I |
        awk -v token="token=$token " 'index($0, token) == 1' > "$output_dir/$mode.log"
    grep -q 'completed=90' "$output_dir/$mode.log"
    adb pull "$remote_trace" "$output_dir/$mode.perfetto-trace" >/dev/null
    adb shell rm "$remote_trace"
    for query in threads frame-path; do
        "$trace_processor" --no-agent query "$output_dir/$mode.perfetto-trace" \
            --query-file "$lab_dir/$query.sql" > "$output_dir/$mode.$query.csv"
    done
done
python3 "$lab_dir/check.py" "$output_dir" | tee "$output_dir/summary.tsv"
