#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
out="${1:-$repo_dir/out/capstone-launch-first-frame}"
trace_processor="${TRACE_PROCESSOR:-trace_processor}"
app=dev.learninglab.framework
run_id="Catalog-$(date +%s)-$$"
mkdir -p "$out"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$out/device.txt"
apk="$repo_dir/app/build/outputs/apk/debug/app-debug.apk"
shasum -a 256 "$apk" | awk '{print $1}' > "$out/apk.sha256"
adb install -r "$apk" >/dev/null

sample=0
for mode in baseline regressed fixed regressed fixed baseline fixed baseline regressed; do
    sample=$((sample + 1))
    token="$run_id-$sample"
    prefix="$out/$sample-$mode"
    adb shell am force-stop "$app"
    if (( sample <= 3 )); then
        trace="/data/misc/perfetto-traces/$token.perfetto-trace"
        adb shell perfetto --background-wait --txt -c - -o "$trace" \
            < "$lab_dir/catalog.pbtxt" > "$prefix.perfetto.log"
        ready=$((SECONDS + 7))
    fi
    adb shell am start -W -n "$app/.CatalogStartupActivity" \
        --es catalog_mode "$mode" --es catalog_token "$token" > "$prefix.launch.txt"
    adb logcat -d -v raw -s CatalogStartup:I |
        awk -v token="token=$token" 'index($0,token) == 1' > "$prefix.app.log"
    if (( sample <= 3 )); then
        remaining=$((ready - SECONDS))
        if (( remaining > 0 )); then sleep "$remaining"; fi
        adb pull "$trace" "$prefix.perfetto-trace" >/dev/null
        adb shell rm "$trace"
        "$trace_processor" --no-agent query "$prefix.perfetto-trace" \
            --query-file "$lab_dir/catalog.sql" > "$prefix.trace.csv"
    fi
done
python3 "$lab_dir/check.py" "$out" | tee "$out/summary.tsv"
