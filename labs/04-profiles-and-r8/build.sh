#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
build_dir="$repo_dir/out/04-profiles-and-r8/builds"
mkdir -p "$build_dir"
cd "$repo_dir"
for treatment in plain baseline r8 startup; do
    ./gradlew :app:assembleBenchmark :app:bundleBenchmark -PprofileExperiment="$treatment" --console=plain \
        | tee "$build_dir/$treatment.log"
    cp app/build/outputs/apk/benchmark/app-benchmark.apk "$build_dir/$treatment.apk"
    cp app/build/outputs/bundle/benchmark/app-benchmark.aab "$build_dir/$treatment.aab"
done
python3 "$lab_dir/inspect.py" "$build_dir" | tee "$build_dir/summary.tsv"
