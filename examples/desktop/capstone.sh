#!/bin/sh
set -eu

if [ "$#" -lt 1 ]; then
    printf '%s\n' "Usage: ./capstone.sh self-test or ./capstone.sh MODE [image.ppm]" >&2
    exit 2
fi

here=$(CDPATH='' cd -- "$(dirname -- "$0")" && pwd)
work=$(mktemp -d "${TMPDIR:-/tmp}/opengl-desktop.XXXXXX")
trap 'rm -f "$work/lab"; rmdir "$work"' EXIT

"${CXX:-clang++}" -std=c++17 -DGL_SILENCE_DEPRECATION -Wall -Wextra -Werror \
    -framework OpenGL "$here/src/capstone.cpp" -o "$work/lab"
"$work/lab" "$@"
