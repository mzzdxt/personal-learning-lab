#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
output_dir="$repo_dir/out/04-profiles-and-r8"
app=dev.learninglab.performance
adb get-state >/dev/null
adb shell getprop ro.build.fingerprint > "$output_dir/device.txt"
adb install -r "$output_dir/builds/baseline.apk" >/dev/null
adb shell cmd package compile --reset "$app" > "$output_dir/reset.txt"
adb shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE \
    -n "$app/androidx.profileinstaller.ProfileInstallReceiver" > "$output_dir/install-profile.txt"
grep -q 'result=1' "$output_dir/install-profile.txt"

printf 'sample\tcompiler_filter\tinitial_display_ms\n' > "$output_dir/runtime.tsv"
sample=0
for filter in verify speed-profile speed-profile verify verify speed-profile; do
    sample=$((sample + 1))
    adb shell am force-stop "$app"
    if [[ "$filter" == speed-profile ]]; then
        adb shell cmd package compile -v -f --force-merge-profile -m "$filter" "$app" \
            > "$output_dir/$sample.compile.txt"
    else
        adb shell cmd package compile -v -f -m "$filter" "$app" > "$output_dir/$sample.compile.txt"
    fi
    adb shell pm art dump "$app" > "$output_dir/$sample.art.txt"
    grep -Fq "[status=$filter]" "$output_dir/$sample.art.txt"
    adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER \
        -n "$app/.MainActivity" > "$output_dir/$sample.am.txt"
    grep -q '^LaunchState: COLD' "$output_dir/$sample.am.txt"
    elapsed=$(awk '/^TotalTime:/ {print $2}' "$output_dir/$sample.am.txt")
    [[ "$elapsed" =~ ^[0-9]+$ ]]
    printf '%s\t%s\t%s\n' "$sample" "$filter" "$elapsed" >> "$output_dir/runtime.tsv"
done
cat "$output_dir/runtime.tsv"

for treatment in r8 startup; do
    adb install -r "$output_dir/builds/$treatment.apk" >/dev/null
    adb shell am start -W -n "$app/.MainActivity" > "$output_dir/$treatment.smoke.txt"
    grep -q '^Status: ok' "$output_dir/$treatment.smoke.txt"
    adb shell pidof "$app" > /dev/null
done
