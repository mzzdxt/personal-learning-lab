#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
cd -- "$repo_dir"

runner_args=(--console=plain)
case "${1:-}" in
    --emulator)
        runner_args+=("-Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR")
        ;;
    "") ;;
    *)
        printf 'Usage: %s [--emulator]\n' "$0" >&2
        exit 2
        ;;
esac

adb get-state >/dev/null
output_dir="$repo_dir/out/01-measure-a-baseline/$(date +%Y%m%d-%H%M%S)-$$"
macro_results="$repo_dir/macrobenchmark/build/outputs/connected_android_test_additional_output/benchmark/connected"
mkdir -p -- "$output_dir"
{
    adb shell getprop ro.build.fingerprint
    adb shell getprop ro.build.version.sdk
} > "$output_dir/device.txt"

for round in 1 2; do
    round_dir="$output_dir/round-$round"
    mkdir -- "$round_dir"
    ./gradlew :macrobenchmark:connectedBenchmarkAndroidTest "${runner_args[@]}" \
        | tee "$round_dir/gradle.log"
    cp -R -- "$macro_results" "$round_dir/results"
    python3 "$lab_dir/summarize.py" "$round_dir/results" | tee "$round_dir/summary.txt"
done
printf 'Benchmark evidence saved to %s\n' "$output_dir"
