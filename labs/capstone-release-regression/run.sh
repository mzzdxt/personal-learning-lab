#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
apks="${1:-$repo_dir/out/12-regression-gate/apks}"
out="${2:-$repo_dir/out/capstone-release-regression}"
trace_processor="${TRACE_PROCESSOR:-trace_processor}"
app=dev.learninglab.performance
id="FeedRelease-$(date +%s)-$$"
mkdir -p "$out"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$out/device.txt"

for mode in baseline regressed fixed; do
    trace="/data/misc/perfetto-traces/$id-$mode.perfetto-trace"
    shasum -a 256 "$apks/$mode.apk" | awk '{print $1}' > "$out/$mode.apk.sha256"
    adb install -r "$apks/$mode.apk" >/dev/null
    adb shell am force-stop "$app"
    adb shell cmd package compile -v -f -m verify "$app" > "$out/$mode.dexopt.txt"
    adb shell pm art dump "$app" > "$out/$mode.art.txt"
    grep -Fq '[status=verify]' "$out/$mode.art.txt"

    adb shell perfetto --background-wait --txt -c - -o "$trace" < "$lab_dir/startup.pbtxt" > "$out/$mode.trace.log"
    ready=$((SECONDS + 8))
    adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$app/.MainActivity" > "$out/$mode.launch.txt"
    pid=$(adb shell pidof -s "$app" | tr -d '\r')
    adb logcat --pid="$pid" -d -v raw -s FeedRelease:I |
        awk '/^mode=/ { print }' > "$out/$mode.app.log"
    remaining=$((ready - SECONDS))
    if (( remaining > 0 )); then sleep "$remaining"; fi
    adb pull "$trace" "$out/$mode.perfetto-trace" >/dev/null
    adb shell rm "$trace"
    "$trace_processor" --no-agent query "$out/$mode.perfetto-trace" --query-file "$lab_dir/startup.sql" > "$out/$mode.trace.csv"
done
python3 "$lab_dir/check.py" "$out" | tee "$out/summary.tsv"
