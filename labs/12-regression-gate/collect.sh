#!/usr/bin/env bash
set -euo pipefail

if (( $# != 4 )); then
    echo "Usage: collect.sh MODE APK ROUND OUTPUT_DIRECTORY" >&2
    exit 2
fi
mode=$1
apk=$2
round=$3
out=$4
case "$mode" in baseline|regressed|fixed) ;; *) exit 2 ;; esac
[[ "$round" =~ ^[A-Za-z0-9-]+$ ]]
app=dev.learninglab.performance
mkdir -p "$out"
adb get-state >/dev/null
fingerprint=$(adb shell getprop ro.build.fingerprint | tr -d '\r')
apk_hash=$(shasum -a 256 "$apk" | awk '{print $1}')
adb install -r "$apk" >/dev/null
adb shell am force-stop "$app"
adb shell cmd package compile -v -f -m verify "$app" > "$out/$round.dexopt.log"
grep -Fq 'actualCompilerFilter=verify' "$out/$round.dexopt.log"
adb shell pm art dump "$app" > "$out/$round.art.log"
grep -Fq '[status=verify]' "$out/$round.art.log"

table="$out/$round.tsv"
printf 'round\tsample\tmode\tfingerprint\tfilter\tapk_sha256\tttid_ms\tsnapshot_ns\trows\tdigest\n' > "$table"
for sample in 1 2 3 4 5; do
    adb shell am force-stop "$app"
    adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$app/.MainActivity" > "$out/$round-$sample.launch.txt"
    grep -q '^LaunchState: COLD' "$out/$round-$sample.launch.txt"
    pid=$(adb shell pidof -s "$app" | tr -d '\r')
    adb logcat --pid="$pid" -d -v raw -s FeedRelease:I |
        awk '/^mode=/ { print }' > "$out/$round-$sample.app.log"
    python3 - "$out/$round-$sample" "$round" "$sample" "$mode" "$fingerprint" "$apk_hash" <<'PY' >> "$table"
from pathlib import Path
import re
import sys

prefix, round_id, sample, mode, fingerprint, apk = sys.argv[1:]
launch = Path(prefix + ".launch.txt").read_text()
total = re.search(r"^TotalTime: (\d+)", launch, re.MULTILINE)
record = Path(prefix + ".app.log").read_text().splitlines()
assert total and len(record) == 1, (launch, record)
values = dict(value.split("=", 1) for value in record[0].split())
assert values["mode"] == mode and int(values["rows"]) == 240, values
print(round_id, sample, mode, fingerprint, "verify", apk, total[1], values["snapshot_ns"], values["rows"], values["digest"], sep="\t")
PY
done
