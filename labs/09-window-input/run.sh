#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/09-window-input}"
app=dev.learninglab.framework
token="FocusLab-$(date +%s)-$$"
mkdir -p "$output_dir"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

events() {
    adb logcat -d -v raw -s FocusLab:I | awk -v token="token=$token " 'index($0, token) == 1'
}

wait_focus() {
    local signal=$1
    local minimum=$2
    for (( attempt = 0; attempt < 35; attempt++ )); do
        if events | awk -v signal="$signal" -v minimum="$minimum" 'index($0,signal){count++} END {exit !(count >= minimum)}'; then
            return
        fi
        sleep 0.25
    done
    events >&2
    return 1
}

snapshot() {
    local label=$1
    adb shell dumpsys window |
        awk -v app="$app" '/mCurrentFocus=Window\{|mFocusedApp=ActivityRecord\{/ && index($0,app) {sub(/[[:space:]]+$/, ""); print}' > "$output_dir/$label.wm.txt"
    adb shell dumpsys input |
        awk -v app="$app" '/FocusedWindows:/ {focus=1; print; next} focus && index($0,app) {sub(/[[:space:]]+$/, ""); print; focus=0}
             focus && /^[[:space:]]*[A-Z][A-Za-z]+[A-Za-z ]+:/ {focus=0}' \
        > "$output_dir/$label.input.txt"
}

size=$(adb shell wm size | tr -d '\r' | awk '{size=$NF} END {print size}')
width=${size%x*}
height=${size#*x}
[[ "$width" =~ ^[0-9]+$ && "$height" =~ ^[0-9]+$ ]]
adb shell am force-stop "$app"
adb shell am start -W -n "$app/.WindowFocusActivity" --es window_token "$token" > "$output_dir/launch.txt"

wait_focus activity_focus=true 1
snapshot activity
adb shell input tap "$((width / 2))" "$((height / 2))"
wait_focus dialog_focus=true 1
snapshot dialog
adb shell input tap "$((width / 2))" "$((height / 2))"
wait_focus activity_focus=true 2
snapshot returned
events > "$output_dir/events.log"
python3 "$lab_dir/check.py" "$output_dir"
