#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/07-service-start-policy}"
app=dev.learninglab.framework
mkdir -p "$output_dir"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

events() {
    adb logcat -d -v raw -s StartLab:I | awk -v token="token=$token " 'index($0, token) == 1'
}

for scenario in visible_service visible_fgs idle_service background_fgs; do
    background=false
    foreground_service=false
    expected='event=running'
    case "$scenario" in
        visible_fgs) foreground_service=true; expected='event=promoted' ;;
        idle_service) background=true; expected='exception=BackgroundServiceStartNotAllowedException' ;;
        background_fgs) background=true; foreground_service=true; expected='exception=ForegroundServiceStartNotAllowedException' ;;
    esac
    token="StartLab-$(date +%s)-$$-$scenario"
    adb shell am force-stop "$app"
    if [[ "$background" == true ]]; then
        adb shell am broadcast --include-stopped-packages -n "$app/.ServiceStartReceiver" \
            --es start_token "$token" --ez start_fgs "$foreground_service" > "$output_dir/$scenario.command.txt"
    else
        adb shell am start -W -n "$app/.ServiceStartActivity" \
            --es start_token "$token" --ez start_fgs "$foreground_service" > "$output_dir/$scenario.command.txt"
    fi
    for (( attempt = 0; attempt < 50; attempt++ )); do
        events > "$output_dir/$scenario.log"
        if grep -q "$expected" "$output_dir/$scenario.log"; then break; fi
        sleep 0.25
    done
    grep -q "$expected" "$output_dir/$scenario.log"
    cat "$output_dir/$scenario.log"
done
