#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/03-first-frame-and-content-ready}"
app_id=dev.learninglab.performance
run_id="FeedStartup-$(date +%s)-$$"
mkdir -p -- "$output_dir"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

sample() {
    local sample_id=$1
    local deferred=$2
    local token="$run_id-$sample_id"
    local package_log="$output_dir/$sample_id.log"

    adb shell am force-stop "$app_id"
    adb shell log -t FeedStartupRun "$token"
    adb shell am start -W -n "$app_id/.StartupWorkActivity" \
        --es startup_token "$token" --ez startup_deferred "$deferred" --ez startup_probe_tap true \
        > "$output_dir/$sample_id.am.txt"
    grep -q '^LaunchState: COLD' "$output_dir/$sample_id.am.txt"
    for (( attempt = 0; attempt < 30; attempt++ )); do
        adb logcat -d -v threadtime -s FeedStartupRun:I FeedStartupLab:I ActivityTaskManager:I |
            awk -v token="$token" -v app="$app_id" '
                index($0, "FeedStartupRun:") && index($0, token) { recording = 1; next }
                recording && (index($0, token) || index($0, app)) { print }
            ' > "$package_log"
        if grep -q 'event=action_completed' "$package_log" && grep -q 'Fully drawn' "$package_log"; then
            return
        fi
        sleep 0.25
    done
    printf 'No readiness and interaction evidence for %s\n' "$sample_id" >&2
    return 1
}

sample eager-1 false
sample deferred-1 true
sample deferred-2 true
sample eager-2 false
sample eager-3 false
sample deferred-3 true
python3 "$lab_dir/summarize.py" "$output_dir" | tee "$output_dir/summary.tsv"
