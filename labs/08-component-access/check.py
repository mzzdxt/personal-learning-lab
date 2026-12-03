#!/usr/bin/env python3
from pathlib import Path
import sys


directory = Path(sys.argv[1])
print("caller\tvisible\tpermission\tprivate\tprotected\tpublic")
for variant in ("opaque", "visible", "authorized"):
    authorized = variant == "authorized"
    inaccessible = "not_found" if variant == "opaque" else "denied"
    expected = {
        "LabPrivateActivity": inaccessible,
        "LabProtectedActivity": "accepted" if authorized else inaccessible,
        "LabPublicActivity": "accepted",
    }
    events = [dict(part.split("=", 1) for part in line.split())
              for line in (directory / f"{variant}.log").read_text().splitlines()]
    query, = [event for event in events if "visible" in event]
    outcome = {event["component"]: event["outcome"] for event in events if "outcome" in event}
    targets = {event["reached"]: event["target_uid"] for event in events if "reached" in event}
    if (
        (query["visible"] == "true") != (variant != "opaque")
        or (query["permission"] == "true") != authorized
        or outcome != expected
        or targets.keys() != {name for name, value in expected.items() if value == "accepted"}
        or any(uid == query["caller_uid"] for uid in targets.values())
    ):
        raise SystemExit(f"{variant}: distinct caller/target, package query, launch outcome or delivery did not match: {events}")
    print(variant, query["visible"], query["permission"], *(outcome[component] for component in expected), sep="\t")
