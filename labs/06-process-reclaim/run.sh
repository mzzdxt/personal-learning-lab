#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
scenario="${1:-shell}"
case "$scenario" in
    shell|pressure) ;;
    *) printf 'Usage: %s [shell|pressure]\n' "$0" >&2; exit 2 ;;
esac
output_dir="$repo_dir/out/06-process-reclaim/$scenario"
app=dev.learninglab.framework
token="ProcessLab-$(date +%s)-$$"
mkdir -p "$output_dir"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$repo_dir/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

pid_for() {
    adb shell pidof "$1" | tr -d '\r'
}

start_probe() {
    adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER \
        -f 0x10200000 -n "$app/.ProcessLabActivity" --es process_token "$token" \
        --ez process_bind "$1" > "$output_dir/$2.am.txt"
    grep -q '^Status: ok' "$output_dir/$2.am.txt"
}

snapshot() {
    adb shell dumpsys activity oom | awk -v app="$app" 'index($0, app) {print}' > "$output_dir/$1.oom.txt"
}

events() {
    adb logcat -d -v raw -s ProcessLab:I | awk -v token="token=$token " 'index($0, token) == 1'
}

adb shell am force-stop "$app"
start_probe true bound
for (( attempt = 0; attempt < 40; attempt++ )); do
    if events | awk '/event=bound/ {found=1} END {exit !found}'; then
        break
    fi
    sleep 0.25
done
events > "$output_dir/binding.log"
grep -q 'event=bound' "$output_dir/binding.log"
snapshot bound
adb shell am force-stop "$app"

token="$token-recovery"
start_probe false foreground
before=$(pid_for "$app")
snapshot foreground
adb shell input keyevent KEYCODE_HOME
for (( attempt = 0; attempt < 40; attempt++ )); do
    if events | awk '/event=stop/ {found=1} END {exit !found}'; then
        break
    fi
    sleep 0.25
done
events > "$output_dir/before.log"
grep -q 'event=save' "$output_dir/before.log"
snapshot stopped
if [[ "$scenario" == pressure ]]; then
    [[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
    [[ $(adb shell getprop ro.build.type | tr -d '\r') == userdebug ]]
    sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
    ndk="${ANDROID_NDK_HOME:-$sdk/ndk/27.0.12077973}"
    abi=$(adb shell getprop ro.product.cpu.abi | tr -d '\r')
    case "$abi" in
        x86_64) triple=x86_64-linux-android ;;
        arm64-v8a) triple=aarch64-linux-android ;;
        *) printf 'Unsupported probe ABI: %s\n' "$abi" >&2; exit 1 ;;
    esac
    toolchains=("$ndk"/toolchains/llvm/prebuilt/*/bin/"$triple"31-clang)
    "${toolchains[0]}" -O2 -Wall -Wextra -Werror "$lab_dir/pressure.c" -o "$output_dir/pressure"
    remote="/data/local/tmp/$token-pressure"
    trap 'adb shell rm -f -- "$remote" >/dev/null 2>&1 || true' EXIT
    adb shell cat /proc/meminfo > "$output_dir/before.meminfo.txt"
    adb push "$output_dir/pressure" "$remote" >/dev/null
    adb shell chmod 755 "$remote"
    adb shell "$remote" "${PRESSURE_MIB:-1200}" > "$output_dir/pressure.log"
    adb logcat -d -v brief -s lowmemorykiller:I lmkd:I |
        awk -v pid="$before" -v app="$app" 'index($0, app) && $0 ~ ("[^0-9]" pid "[^0-9]") {print}' \
        > "$output_dir/lmkd.log"
else
    adb shell am kill "$app"
fi

for (( attempt = 0; attempt < 30; attempt++ )); do
    if [[ -z $(pid_for "$app") ]]; then
        break
    fi
    sleep 0.35
done
if [[ -n $(pid_for "$app") ]]; then
    printf 'Target PID %s survived %s; see %s\n' "$before" "$scenario" "$output_dir" >&2
    exit 1
fi
start_probe false returned
after=$(pid_for "$app")
[[ "$before" != "$after" ]]
events > "$output_dir/after.log"
python3 "$lab_dir/check.py" "$output_dir" "$scenario" "$before" "$after"
