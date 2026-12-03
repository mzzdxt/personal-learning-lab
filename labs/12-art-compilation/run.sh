#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
out="${1:-$repo_dir/out/12-art-compilation}"
trace_processor="${TRACE_PROCESSOR:-trace_processor}"
app=dev.learninglab.framework
apk="$repo_dir/app/build/outputs/apk/artProbe/app-artProbe.apk"
mkdir -p "$out"
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$out/device.txt"
shasum -a 256 "$apk" | awk '{print $1}' > "$out/apk.sha256"
unzip -p "$apk" classes.dex | shasum -a 256 | awk '{print $1}' > "$out/classes.dex.sha256"
adb install -r "$apk" >/dev/null
sample=0
for filter in verify speed speed verify verify speed; do
    sample=$((sample + 1))
    token="ArtLab-$(date +%s)-$$-$sample"
    adb shell am force-stop "$app"
    adb shell cmd package compile -v -f -m "$filter" "$app" > "$out/$sample.compile.txt"
    adb shell pm art dump "$app" > "$out/$sample.art.txt"
    grep -Fq "[status=$filter]" "$out/$sample.art.txt"
    if (( sample <= 2 )); then
        trace="/data/misc/perfetto-traces/$token.perfetto-trace"
        adb shell perfetto --background-wait --txt -c - -o "$trace" \
            < "$lab_dir/art.pbtxt" > "$out/$filter.perfetto.log"
        ready=$((SECONDS + 9))
    fi
    adb shell am start -W -n "$app/.ArtStartupActivity" --es art_token "$token" > "$out/$sample.launch.txt"
    grep -q '^LaunchState: COLD' "$out/$sample.launch.txt"
    adb logcat -d -v raw -s ArtLab:I |
        awk -v token="token=$token " 'index($0,token) == 1' > "$out/$sample.app.txt"
    if (( sample <= 2 )); then
        remaining=$((ready - SECONDS))
        if (( remaining > 0 )); then sleep "$remaining"; fi
        adb pull "$trace" "$out/$filter.perfetto-trace" >/dev/null
        adb shell rm "$trace"
        "$trace_processor" --no-agent query "$out/$filter.perfetto-trace" \
            --query-file "$lab_dir/prepare.sql" > "$out/$filter.trace.csv"
    fi
done
python3 "$lab_dir/check.py" "$out" | tee "$out/summary.tsv"
