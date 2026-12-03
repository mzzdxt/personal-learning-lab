#!/usr/bin/env bash
set -euo pipefail

echo "host=$(uname -sm)"
if [[ "$(uname -s)" != Linux ]]; then
    echo 'AOSP build and Cuttlefish launch require a Linux host.' >&2
    exit 1
fi
for required in adb repo python3; do command -v "$required" >/dev/null; done
python3 - <<'PY'
import fcntl
import os

try:
    with os.fdopen(os.open("/dev/kvm", os.O_RDWR | os.O_CLOEXEC), "rb", buffering=0) as kvm:
        version = fcntl.ioctl(kvm, 0xAE00, 0)
except OSError as error:
    raise SystemExit(f"KVM API unavailable: {error}") from None
if version != 12:
    raise SystemExit(f"Unexpected KVM API version {version}")
print(f"kvm_api={version}")
PY
df -h .
