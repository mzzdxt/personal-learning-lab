#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
out="${1:-$repo_dir/out/12-regression-gate}"
mkdir -p "$out/apks"
out=$(cd -- "$out" && pwd)
cd "$repo_dir"

for mode in baseline regressed fixed; do
    ./gradlew :app:assembleBenchmark "-PfeedReleaseExperiment=$mode" --console=plain > "$out/$mode.build.log" 2>&1
    cp app/build/outputs/apk/benchmark/app-benchmark.apk "$out/apks/$mode.apk"
done
