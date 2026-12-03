#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
source "$lab_dir/ndk.sh"
out="${1:-$repo_dir/out/14-native-cpu}"
app=dev.learninglab.performance
run_id="Native-$(date +%s)-$$"
apk="$repo_dir/app/build/outputs/apk/nativeProbe/app-nativeProbe.apk"
mkdir -p "$out"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$out/device.txt"
adb shell simpleperf list > "$out/simpleperf-events.txt"
abi=$(adb shell getprop ro.product.cpu.abi | tr -d '\r')
case "$abi" in x86_64|arm64-v8a) ;; *) echo "Unsupported ABI: $abi" >&2; exit 2 ;; esac
echo "$abi" > "$out/abi.txt"
shasum -a 256 "$apk" | awk '{print $1}' > "$out/apk.sha256"

native_name=libfeed_probe.so
unstripped="$repo_dir/app/build/native-lab/symbols/$abi/$native_name"
unzip -p "$apk" "lib/$abi/$native_name" > "$out/packaged.so"
build_id=$("$toolchain/llvm-readelf" -n "$unstripped" | awk '/Build ID:/ {print $3}')
apk_build_id=$("$toolchain/llvm-readelf" -n "$out/packaged.so" | awk '/Build ID:/ {print $3}')
[[ -n "$build_id" && "$apk_build_id" == "$build_id" ]]
echo "$build_id" > "$out/build-id.txt"
mkdir -p "$out/symbols/$build_id"
cp "$unstripped" "$out/symbols/$build_id/$native_name"
printf '0x%s=%s/%s\n' "$build_id" "$build_id" "$native_name" > "$out/symbols/build_id_list"
adb install -r "$apk" >/dev/null

for mode in scan index; do
    token="$run_id-$mode"
    remote="/data/local/tmp/$token.perf.data"
    adb shell am force-stop "$app"
    adb shell am start -W -n "$app/.NativeFeedActivity" --es native_mode "$mode" --es native_token "$token" > "$out/$mode.launch.txt"
    for (( attempt = 0; attempt < 25; attempt++ )); do
        adb logcat -d -v raw -s NativeFeed:I |
            awk -v token="token=$token " 'index($0,token) == 1' > "$out/$mode.app.log"
        if grep -q 'event=ready' "$out/$mode.app.log"; then break; fi
        sleep .2
    done
    grep -q 'event=ready' "$out/$mode.app.log"
    adb shell simpleperf record --app "$app" --duration 7 --call-graph fp -e cpu-clock -f 500 -o "$remote" > "$out/$mode.record.txt" 2>&1
    adb pull "$remote" "$out/$mode.perf.data" >/dev/null
    adb shell rm "$remote"
    for (( attempt = 0; attempt < 50; attempt++ )); do
        adb logcat -d -v raw -s NativeFeed:I |
            awk -v token="token=$token " 'index($0,token) == 1' > "$out/$mode.app.log"
        if grep -q 'event=done' "$out/$mode.app.log"; then break; fi
        sleep .3
    done
done
PYTHONPATH="$ndk/simpleperf${PYTHONPATH:+:$PYTHONPATH}" python3 "$lab_dir/profile.py" "$out" | tee "$out/summary.tsv"
