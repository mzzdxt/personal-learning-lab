#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/08-detail-load}"
app=dev.learninglab.performance
run_id="DetailLab-$(date +%s)-$$"
mkdir -p "$output_dir"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null
port_file="$output_dir/$run_id.port"
reverse_set=false
python3 -u "$lab_dir/server.py" "$port_file" > "$output_dir/server.jsonl" &
server_pid=$!
cleanup() {
    if [[ "$reverse_set" == true ]]; then
        adb reverse --remove tcp:18608 >/dev/null 2>&1 || true
    fi
    kill "$server_pid" >/dev/null 2>&1 || true
    wait "$server_pid" 2>/dev/null || true
    rm -f "$port_file"
}
trap cleanup EXIT
for (( attempt = 0; attempt < 30; attempt++ )); do
    if [[ -s "$port_file" ]]; then break; fi
    sleep 0.1
done
port=$(cat "$port_file")
[[ "$port" =~ ^[0-9]+$ ]]
adb reverse --no-rebind tcp:18608 "tcp:$port"
reverse_set=true

adb shell am force-stop "$app"
adb shell am start -W -n "$app/.DetailLoadActivity" --es detail_token "$run_id" > "$output_dir/launch.txt"
for (( attempt = 0; attempt < 100; attempt++ )); do
    adb logcat -d -v raw -s DetailLab:I |
        awk -v token="token=$run_id" 'index($0, token) == 1' > "$output_dir/all.log"
    if grep -q 'done=true' "$output_dir/all.log"; then break; fi
    if grep -q 'failed=true' "$output_dir/all.log"; then break; fi
    sleep 0.25
done
grep -q 'done=true' "$output_dir/all.log"
for mode in baseline network index stream cached; do
    awk -v token="token=$run_id-$mode " 'index($0, token) == 1' "$output_dir/all.log" > "$output_dir/$mode.log"
done
python3 "$lab_dir/check.py" "$output_dir" | tee "$output_dir/summary.tsv"
