#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/02-binder-calls}"
app_id=dev.learninglab.framework
mkdir -p -- "$output_dir"

adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

for scenario in local_sync remote_sync remote_async local_async; do
    token="binder-$(date +%s)-$$-$scenario"
    adb shell am force-stop "$app_id"
    adb shell am start -W -n "$app_id/.BinderProbeActivity" \
        --es binder_case "$scenario" --es binder_token "$token" \
        > "$output_dir/$scenario.am.txt"
    grep -q '^Status: ok' "$output_dir/$scenario.am.txt"
    log_file="$output_dir/$scenario.log"
    for (( attempt = 0; attempt < 30; attempt++ )); do
        adb logcat -d -v raw -s BinderLab:I | awk -v token="token=$token " 'index($0, token) == 1' > "$log_file"
        if grep -q 'event=client_return' "$log_file"; then
            if [[ "$scenario" != *_async ]] || grep -q 'event=client_callback' "$log_file"; then
                break
            fi
        fi
        sleep 0.5
    done
done

python3 "$lab_dir/check.py" "$output_dir" | tee "$output_dir/summary.tsv"
