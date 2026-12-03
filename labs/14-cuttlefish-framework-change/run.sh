#!/usr/bin/env bash
set -euo pipefail

if (( $# != 3 )); then
    echo 'Usage: ANDROID_SERIAL=SERIAL run.sh baseline|patched APK OUTPUT_DIRECTORY' >&2
    exit 2
fi
mode=$1
apk=$2
out=$3
case "$mode" in baseline|patched) ;; *) exit 2 ;; esac
: "${ANDROID_SERIAL:?Select the intended Cuttlefish instance}"
app=dev.learninglab.framework
adb get-state >/dev/null
product=$(adb shell getprop ro.product.name | tr -d '\r')
type=$(adb shell getprop ro.build.type | tr -d '\r')
if [[ "$product" != aosp_cf_* || "$type" != userdebug ]]; then
    echo "Expected a userdebug aosp_cf product, found $product/$type" >&2
    exit 1
fi
if [[ $(adb shell getprop sys.boot_completed | tr -d '\r') != 1 ]]; then
    echo 'Wait for sys.boot_completed=1 before collecting samples.' >&2
    exit 1
fi
mkdir -p "$out"
adb shell getprop ro.build.fingerprint > "$out/$mode.fingerprint.txt"
adb shell getprop ro.build.version.incremental > "$out/$mode.build.txt"
boot_id=$(adb shell cat /proc/sys/kernel/random/boot_id | tr -d '\r')
if [[ ! "$boot_id" =~ ^[[:xdigit:]]{8}(-[[:xdigit:]]{4}){3}-[[:xdigit:]]{12}$ ]]; then
    echo 'Could not read a valid kernel boot ID.' >&2
    exit 1
fi
printf '%s\n' "$boot_id" > "$out/$mode.boot-id.txt"

sha256sum "$apk" | awk '{print $1}' > "$out/$mode.apk.sha256"
adb shell sha256sum /system/framework/framework.jar | awk '{print $1}' > "$out/$mode.framework.sha256"
if [[ -n "${EXPECTED_FRAMEWORK_JAR:-}" ]]; then
    sha256sum "$EXPECTED_FRAMEWORK_JAR" | awk '{print $1}' > "$out/$mode.built-framework.sha256"
    if ! cmp -s "$out/$mode.built-framework.sha256" "$out/$mode.framework.sha256"; then
        echo "Mounted framework.jar differs from the expected $mode build." >&2
        exit 1
    fi
fi
adb install -r "$apk" >/dev/null
app_path=$(adb shell pm path "$app" | tr -d '\r' | sed -n 's/^package://p')
if [[ ! "$app_path" =~ ^/[A-Za-z0-9_./~+=-]+$ ]]; then
    echo 'Expected a single installed APK from pm path.' >&2
    exit 1
fi
printf '%s\n' "$app_path" > "$out/$mode.apk-path.txt"
adb shell sha256sum "$app_path" | awk '{print $1}' > "$out/$mode.installed-apk.sha256"
if ! cmp -s "$out/$mode.apk.sha256" "$out/$mode.installed-apk.sha256"; then
    echo 'Installed APK does not match the requested input.' >&2
    exit 1
fi

for sample in 1 2 3; do
    prefix="$out/$mode.$sample"
    adb shell am force-stop "$app"
    adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$app/.MainActivity" > "$prefix.launch.txt"
    grep -q '^LaunchState: COLD' "$prefix.launch.txt"
    pid=$(adb shell pidof -s "$app" | tr -d '\r')
    adb logcat -b main -b system --pid="$pid" -d -v threadtime -s FrameworkLab:I LearningLabResume:I > "$prefix.log"
    python3 - "$mode" "$pid" "$prefix.log" <<'PY'
from pathlib import Path
import re
import sys

mode, pid, filename = sys.argv[1:]
rows = Path(filename).read_text().splitlines()
resume = [
    i for i, row in enumerate(rows)
    if re.search(rf"FrameworkLab\s*:\s+Activity\.onResume\s+pid={pid}\b", row)
]
markers = [
    i for i, row in enumerate(rows)
    if re.search(r"LearningLabResume\s*:\s+resumed_before_window", row)
]
assert resume, rows
if mode == "patched":
    assert len(markers) == 1 and resume[0] < markers[0], rows
    assert re.search(rf"\s{pid}\s+{pid}\s+I\s+LearningLabResume:", rows[markers[0]]), rows
else:
    assert not markers, rows
PY
done
