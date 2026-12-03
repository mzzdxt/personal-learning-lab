#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
out="${1:-$repo_dir/out/10-background-refresh}"
app=dev.learninglab.performance
run_id="Refresh-$(date +%s)-$$"
mkdir -p "$out"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$out/device.txt"
adb shell dumpsys battery > "$out/battery.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

port_file="$out/$run_id.port"
python3 -u "$lab_dir/server.py" "$port_file" > "$out/server.jsonl" &
server_pid=$!
reverse_set=false
screen_asleep=false
cleanup() {
    if [[ "$screen_asleep" == true ]]; then adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true; fi
    if [[ "$reverse_set" == true ]]; then adb reverse --remove tcp:18610 >/dev/null 2>&1 || true; fi
    kill "$server_pid" >/dev/null 2>&1 || true
    wait "$server_pid" 2>/dev/null || true
    rm -f "$port_file"
}
trap cleanup EXIT
for (( attempt = 0; attempt < 30; attempt++ )); do
    if [[ -s "$port_file" ]]; then break; fi
    sleep .1
done
port=$(cat "$port_file")
[[ "$port" =~ ^[0-9]+$ ]]
adb reverse --no-rebind tcp:18610 "tcp:$port"
reverse_set=true

case "${REFRESH_FIRST:-poll}" in
    poll) modes=(poll batch) ;;
    batch) modes=(batch poll) ;;
    *) echo "REFRESH_FIRST must be poll or batch" >&2; exit 2 ;;
esac
for mode in "${modes[@]}"; do
    token="$run_id-$mode"
    adb shell am force-stop "$app"
    adb shell input keyevent KEYCODE_WAKEUP
    adb shell dumpsys batterystats "$app" > "$out/$mode.battery-before.txt"
    adb shell dumpsys powerstats > "$out/$mode.power-before.txt"
    adb shell am start -W -n "$app/.RefreshScheduleActivity" --es refresh_token "$token" --es refresh_mode "$mode" > "$out/$mode.launch.txt"
    adb shell input keyevent KEYCODE_HOME
    adb shell input keyevent KEYCODE_SLEEP
    screen_asleep=true
    adb shell dumpsys power > "$out/$mode.screen-before.txt"
    for (( attempt = 0; attempt < 110; attempt++ )); do
        adb logcat -d -v raw -s RefreshLab:I |
            awk -v token="token=$token " 'index($0,token) == 1' > "$out/$mode.app.log"
        completed=$(awk '/event=complete / { n++ } END { print n+0 }' "$out/$mode.app.log")
        if [[ "$mode" == poll && "$completed" == 4 || "$mode" == batch && "$completed" == 1 ]]; then break; fi
        sleep .5
    done
    adb shell dumpsys power > "$out/$mode.screen-after.txt"
    adb shell dumpsys jobscheduler "$app" > "$out/$mode.jobs.txt"
    adb shell dumpsys batterystats "$app" > "$out/$mode.battery-after.txt"
    adb shell dumpsys powerstats > "$out/$mode.power-after.txt"
    adb shell input keyevent KEYCODE_WAKEUP
    screen_asleep=false
done

python3 "$lab_dir/check.py" "$out" | tee "$out/summary.tsv"
