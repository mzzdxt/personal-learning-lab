#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/01-launch-to-first-frame}"
package_name=dev.learninglab.framework
component="$package_name/.MainActivity"
run_id="FrameworkLab-$(date +%s)-$$"
mkdir -p -- "$output_dir"

adb get-state >/dev/null
{
    adb shell getprop ro.build.fingerprint
    adb shell getprop ro.build.version.sdk
} > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

capture() {
    local scenario=$1
    shift
    local remote_trace="/data/misc/perfetto-traces/$run_id-$scenario.perfetto-trace"
    local marker="$run_id/$scenario"
    adb shell perfetto --background-wait --txt -c - -o "$remote_trace" \
        < "$lab_dir/startup.pbtxt" > "$output_dir/$scenario.perfetto.log"
    adb shell log -t FrameworkLabRun "$marker"
    adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER \
        -f 0x10200000 -n "$component" "$@" | tee "$output_dir/$scenario.am.txt"
    grep -q '^Status: ok' "$output_dir/$scenario.am.txt"
    adb shell pidof "$package_name" | tr -d '\r' > "$output_dir/$scenario.pid.txt"
    sleep 6
    adb pull "$remote_trace" "$output_dir/$scenario.perfetto-trace" >/dev/null
    adb shell rm "$remote_trace"
    adb logcat -d -v threadtime -s FrameworkLabRun:I FrameworkLab:I ActivityTaskManager:I |
        awk -v marker="$marker" -v package_name="$package_name" '
            index($0, marker) { recording = 1; next }
            recording && ($0 ~ /I FrameworkLab *:/ || index($0, package_name)) { print }
        ' > "$output_dir/$scenario.logcat.txt"
}

adb shell am force-stop "$package_name"
capture cold
adb shell input keyevent KEYCODE_HOME
capture process_alive
adb shell am force-stop "$package_name"
capture delayed_cold --ez lab_delay true

cmp "$output_dir/cold.pid.txt" "$output_dir/process_alive.pid.txt"
if cmp -s "$output_dir/cold.pid.txt" "$output_dir/delayed_cold.pid.txt"; then
    printf '%s\n' "Expected a new PID for delayed cold startup" >&2
    exit 1
fi
printf 'Startup evidence saved to %s\n' "$output_dir"
