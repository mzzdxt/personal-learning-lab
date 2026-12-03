#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
out="${1:-$repo_dir/out/09-sustained-load}"
trace_processor="${TRACE_PROCESSOR:-trace_processor}"
app=dev.learninglab.performance
run_id="Sustain-$(date +%s)-$$"
mkdir -p "$out"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$out/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

case "${SUSTAIN_FIRST:-bounded}" in
    bounded) modes=(bounded saturated) ;;
    saturated) modes=(saturated bounded) ;;
    *) echo "SUSTAIN_FIRST must be bounded or saturated" >&2; exit 2 ;;
esac
for mode in "${modes[@]}"; do
    token="$run_id-$mode"
    trace="/data/misc/perfetto-traces/$token.perfetto-trace"
    adb shell am force-stop "$app"
    adb shell dumpsys thermalservice > "$out/$mode.thermal-before.txt"
    adb shell perfetto --background-wait --txt -c - -o "$trace" \
        < "$lab_dir/sustain.pbtxt" > "$out/$mode.perfetto.log"
    ready=$((SECONDS + 49))
    adb shell am start -W -n "$app/.SustainLabActivity" \
        --es sustain_token "$token" --es sustain_mode "$mode" > "$out/$mode.launch.txt"
    remaining=$((ready - SECONDS))
    if (( remaining > 0 )); then sleep "$remaining"; fi
    adb logcat -d -v raw -s SustainLab:I |
        awk -v token="token=$token " 'index($0,token) == 1' > "$out/$mode.app.log"
    adb shell dumpsys thermalservice > "$out/$mode.thermal-after.txt"
    adb pull "$trace" "$out/$mode.perfetto-trace" >/dev/null
    adb shell rm "$trace"
    "$trace_processor" --no-agent query "$out/$mode.perfetto-trace" \
        --query-file "$lab_dir/sustain.sql" > "$out/$mode.trace.csv"
    if [[ "$mode" == "${modes[0]}" ]]; then sleep "${SUSTAIN_REST_SECONDS:-15}"; fi
done
python3 "$lab_dir/check.py" "$out" | tee "$out/summary.tsv"
