#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
out="${1:-$repo_dir/out/13-camera-hal}"
trace_processor="${TRACE_PROCESSOR:-trace_processor}"
app=dev.learninglab.framework
run_id="Camera-$(date +%s)-$$"
trace="/data/misc/perfetto-traces/$run_id.perfetto-trace"
mkdir -p "$out"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$out/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

camera_args=()
if [[ -n "${CAMERA_ID:-}" ]]; then camera_args=(--es camera_id "$CAMERA_ID"); fi
adb shell pm revoke "$app" android.permission.CAMERA
adb shell am force-stop "$app"
adb shell am start -W -n "$app/.CameraProbeActivity" --es camera_token "$run_id-denied" > "$out/denied.launch.txt"
adb logcat -d -v raw -s CameraLab:I |
    awk -v token="token=$run_id-denied " 'index($0,token) == 1' > "$out/denied.app.log"
adb shell pm grant "$app" android.permission.CAMERA
adb shell am force-stop "$app"
adb shell service list > "$out/services.txt"
adb shell lshal > "$out/lshal.txt" 2> "$out/lshal.stderr.txt" || true
adb shell ps -A > "$out/processes.txt"
adb shell dumpsys media.camera > "$out/camera-before.txt"
adb shell perfetto --background-wait --txt -c - -o "$trace" < "$lab_dir/camera.pbtxt" > "$out/perfetto.log"
ready=$((SECONDS + 8))
adb shell am start -W -n "$app/.CameraProbeActivity" --es camera_token "$run_id-granted" ${camera_args[@]+"${camera_args[@]}"} > "$out/granted.launch.txt"
for (( attempt = 0; attempt < 24; attempt++ )); do
    adb logcat -d -v raw -s CameraLab:I |
        awk -v token="token=$run_id-granted " 'index($0,token) == 1' > "$out/granted.app.log"
    images=$(awk '/event=image / { n++ } END { print n+0 }' "$out/granted.app.log")
    results=$(awk '/event=result / { n++ } END { print n+0 }' "$out/granted.app.log")
    if (( images >= 3 && results >= 3 )); then break; fi
    sleep .25
done
adb shell dumpsys media.camera > "$out/camera-open.txt"
remaining=$((ready - SECONDS))
if (( remaining > 0 )); then sleep "$remaining"; fi
adb pull "$trace" "$out/camera.perfetto-trace" >/dev/null
adb shell rm "$trace"
adb shell am force-stop "$app"
adb shell dumpsys media.camera > "$out/camera-closed.txt"
"$trace_processor" --no-agent query "$out/camera.perfetto-trace" --query-file "$lab_dir/camera.sql" > "$out/trace.csv"
"$trace_processor" --no-agent query "$out/camera.perfetto-trace" --query-file "$lab_dir/binder.sql" > "$out/binder.csv"
python3 "$lab_dir/check.py" "$out" | tee "$out/summary.tsv"
