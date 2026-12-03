#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/08-component-access}"
target=dev.learninglab.framework
caller=dev.learninglab.accessprobe
mkdir -p "$output_dir"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" > "$output_dir/provider.install.txt"
adb shell dumpsys package "$target" |
    awk '/Package \[|versionCode=|ACCESS_LAB_DETAIL/ {sub(/[[:space:]]+$/, ""); print}' \
    > "$output_dir/provider.package.txt"

for variant in opaque visible authorized; do
    apk="$repo_dir/access-probe/build/outputs/apk/$variant/debug/access-probe-$variant-debug.apk"
    adb install -r "$apk" > "$output_dir/$variant.install.txt"
    adb shell am force-stop "$target"
    adb shell am force-stop "$caller.$variant"
    token="AccessLab-$(date +%s)-$$-$variant"
    adb shell am start -W -n "$caller.$variant/$caller.AccessProbeActivity" \
        --es access_token "$token" > "$output_dir/$variant.am.txt"
    for (( attempt = 0; attempt < 35; attempt++ )); do
        adb logcat -d -v raw -s AccessLab:I |
            awk -v token="token=$token " 'index($0, token) == 1' > "$output_dir/$variant.log"
        if [[ "$variant" == authorized ]] && ! grep -q 'reached=LabProtectedActivity' "$output_dir/$variant.log"; then
            sleep 0.25
            continue
        fi
        if grep -q 'reached=LabPublicActivity' "$output_dir/$variant.log"; then break; fi
        sleep 0.25
    done
done
python3 "$lab_dir/check.py" "$output_dir" | tee "$output_dir/summary.tsv"
