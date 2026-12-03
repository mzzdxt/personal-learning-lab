#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/04-zygote-and-system-server}"
app_id=dev.learninglab.framework
mkdir -p -- "$output_dir"

adb get-state >/dev/null
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null
{
    for property in ro.build.fingerprint ro.build.version.sdk ro.product.cpu.abilist \
        ro.zygote init.svc.zygote init.svc.zygote_secondary sys.boot_completed; do
        value=$(adb shell getprop "$property" | tr -d '\r')
        printf '%s=%s\n' "$property" "$value"
    done
    adb shell service check activity
    adb shell service check activity_task
    adb shell service check window
} > "$output_dir/platform.txt"

snapshot() {
    local label=$1
    adb shell ps -A -o PID,PPID,NAME |
        awk -v app="$app_id" 'NR == 1 || $1 == 1 || $3 ~ /zygote/ || $3 == "system_server" || $3 == app { sub(/[[:space:]]+$/, ""); print }' \
        > "$output_dir/$label.ps.txt"
}

adb shell am force-stop "$app_id"
snapshot before
for scenario in first second; do
    adb shell am start -W -n "$app_id/.MainActivity" > "$output_dir/$scenario.am.txt"
    grep -q '^Status: ok' "$output_dir/$scenario.am.txt"
    snapshot "$scenario"
    pid=$(adb shell pidof "$app_id" | tr -d '\r')
    adb logcat -b events -d -v brief -s am_proc_start:I |
        awk -v pid="$pid" -v app="$app_id" 'index($0, "," pid ",") && index($0, app)' \
        > "$output_dir/$scenario.events.txt"
    adb shell am force-stop "$app_id"
done

python3 "$lab_dir/check.py" "$output_dir"
