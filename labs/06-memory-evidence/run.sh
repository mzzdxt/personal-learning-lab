#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="${1:-$repo_dir/out/06-memory-evidence}"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
hprof_conv="${HPROF_CONV:-$sdk/platform-tools/hprof-conv}"
app=dev.learninglab.performance
mkdir -p "$output_dir"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

for mode in retain release allocate reuse unbounded bounded; do
    token="MemoryLab-$(date +%s)-$$-$mode"
    adb shell am force-stop "$app"
    adb shell am start -W -n "$app/.MemoryProbeActivity" \
        --es memory_mode "$mode" --es memory_token "$token" > "$output_dir/$mode.am.txt"
    if [[ "$mode" == retain || "$mode" == release ]]; then
        adb logcat -d -v raw -s MemoryLab:I |
            awk -v token="token=$token " 'index($0, token) == 1' > "$output_dir/$mode.ready.txt"
        grep -q 'ready=true' "$output_dir/$mode.ready.txt"
        remote="/data/local/tmp/$token.hprof"
        adb shell am dumpheap -g "$app" "$remote" > "$output_dir/$mode.dump.txt"
        adb pull "$remote" "$output_dir/$mode.android.hprof" >/dev/null
        adb shell rm "$remote"
        "$hprof_conv" "$output_dir/$mode.android.hprof" "$output_dir/$mode.hprof"
        adb shell am start -W -f 0x20000000 -n "$app/.MemoryProbeActivity" \
            --es memory_mode "$mode" --es memory_token "$token" --ez memory_verify true \
            > "$output_dir/$mode.verify.am.txt"
    fi
    for (( attempt = 0; attempt < 45; attempt++ )); do
        adb logcat -d -v raw -s MemoryLab:I |
            awk -v token="token=$token " 'index($0, token) == 1 && !/ready=true/' > "$output_dir/$mode.log"
        if [[ -s "$output_dir/$mode.log" ]]; then break; fi
        sleep 0.25
    done
    grep -q "mode=$mode" "$output_dir/$mode.log"
    cat "$output_dir/$mode.log"
done

python3 "$lab_dir/verify.py" "$output_dir" | tee "$output_dir/summary.tsv"
