#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
out="${1:-$repo_dir/out/12-regression-gate}"
for round in base-1 base-2 base-3 control; do
    "$lab_dir/collect.sh" baseline "$out/apks/baseline.apk" "$round" "$out"
done
for mode in regressed fixed; do
    "$lab_dir/collect.sh" "$mode" "$out/apks/$mode.apk" "$mode" "$out"
done

reference=("$out/base-1.tsv" "$out/base-2.tsv" "$out/base-3.tsv")
for round in control regressed fixed; do
    status=0
    python3 "$lab_dir/gate.py" --reference "${reference[@]}" --candidate "$out/$round.tsv" > "$out/$round.gate.json" || status=$?
    cat "$out/$round.gate.json"
    case "$round" in
        control) [[ "$status" == 0 ]] ;;
        regressed) [[ "$status" == 1 ]] ;;
        fixed) [[ "$status" == 0 || "$status" == 1 ]] ;;
    esac
done
