#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/05-activity-task}"
app_id=dev.learninglab.framework
mkdir -p "$output_dir"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint | tr -d '\r' > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

for scenario in standard top buried_top clear clear_top; do
    token="TaskLab-$(date +%s)-$$-$scenario"
    adb shell am force-stop "$app_id"
    adb shell am start -W -n "$app_id/.TaskProbeActivity" --es task_case "$scenario" \
        --es task_token "$token" > "$output_dir/$scenario.am.txt"
    for (( attempt = 0; attempt < 25; attempt++ )); do
        adb logcat -d -v raw -s TaskLab:I |
            awk -v token="token=$token " 'index($0, token) == 1' > "$output_dir/$scenario.log"
        if grep -q 'event=settled' "$output_dir/$scenario.log"; then
            break
        fi
        sleep 0.25
    done
    adb shell dumpsys activity activities |
        awk -v app="$app_id" '/Hist[[:space:]]+#[0-9]+:/ && index($0, app) {sub(/[[:space:]]+$/, ""); print}' \
        > "$output_dir/$scenario.stack.txt"
done
python3 "$lab_dir/check.py" "$output_dir" | tee "$output_dir/summary.tsv"
