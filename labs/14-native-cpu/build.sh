#!/usr/bin/env bash
set -euo pipefail

lab_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_dir=$(cd -- "$lab_dir/../.." && pwd)
source "$lab_dir/ndk.sh"
build_dir="$repo_dir/app/build/native-lab"
for abi in x86_64 arm64-v8a; do
    case "$abi" in
        x86_64) target=x86_64-linux-android29 ;;
        arm64-v8a) target=aarch64-linux-android29 ;;
    esac
    symbols="$build_dir/symbols/$abi"
    payload="$build_dir/apk-libs/$abi"
    mkdir -p "$symbols" "$payload"
    "$toolchain/$target-clang++" -O2 -g -fPIC -fno-omit-frame-pointer -fvisibility=hidden \
        -shared -static-libstdc++ -Wl,--build-id=sha1 "$lab_dir/feed_probe.cc" -o "$symbols/libfeed_probe.so"
    "$toolchain/llvm-strip" --strip-all -o "$payload/libfeed_probe.so" "$symbols/libfeed_probe.so"
done
cd "$repo_dir"
./gradlew :app:assembleNativeProbe --console=plain
