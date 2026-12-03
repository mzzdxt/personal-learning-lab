# Shared tool locations, sourced by this lab's build and recording scripts.
ndk="${ANDROID_NDK_HOME:-${ANDROID_HOME:?Set ANDROID_HOME or ANDROID_NDK_HOME}/ndk/27.0.12077973}"
case "$(uname -s)" in
    Darwin) host_tag=darwin-x86_64; perf_host=darwin ;;
    Linux) host_tag=linux-x86_64; perf_host=linux ;;
    *) echo 'Use a macOS or Linux NDK host' >&2; exit 2 ;;
esac
toolchain="$ndk/toolchains/llvm/prebuilt/$host_tag/bin"
simpleperf="$ndk/simpleperf/bin/$perf_host/x86_64/simpleperf"
