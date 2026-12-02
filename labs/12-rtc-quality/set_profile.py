"""Set the lab TURN link profile without restarting an active call."""

import argparse
import json
from pathlib import Path
from tempfile import NamedTemporaryFile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("profile", type=Path)
    parser.add_argument("condition", choices=("clean", "weak"))
    args = parser.parse_args()

    profile = {"delay_ms": 0, "jitter_ms": 0, "loss_percent": 0}
    if args.condition == "weak":
        profile.update(delay_ms=120, jitter_ms=30, loss_percent=22)
    args.profile.parent.mkdir(parents=True, exist_ok=True)
    with NamedTemporaryFile(mode="w", dir=args.profile.parent, delete=False) as temporary:
        path = Path(temporary.name)
        json.dump(profile, temporary)
    try:
        path.replace(args.profile)
    finally:
        path.unlink(missing_ok=True)
    print(args.condition, json.dumps(profile))


if __name__ == "__main__":
    main()
