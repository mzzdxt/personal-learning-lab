#!/usr/bin/env python3
from hashlib import sha256
from pathlib import Path
import json
import sys
from zipfile import ZipFile


directory = Path(sys.argv[1])
entries = {}
print("build\tapk_bytes\tdex_bytes\tdex_count\tbaseline_bytes\tdex_marked_startup")
for name in ("plain", "baseline", "r8", "startup"):
    apk = directory / f"{name}.apk"
    with ZipFile(apk) as archive:
        dex = [item for item in archive.namelist() if item.startswith("classes") and item.endswith(".dex")]
        sizes = [archive.getinfo(item).file_size for item in dex]
        profile = archive.read("assets/dexopt/baseline.prof")
        entries[name] = (sha256(archive.read("classes.dex")).hexdigest(), profile)
    with ZipFile(directory / f"{name}.aab") as archive:
        metadata = "BUNDLE-METADATA/com.android.tools/r8.json"
        r8 = json.loads(archive.read(metadata)) if metadata in archive.namelist() else {}
        startup = sum(bool(entry["startup"]) for entry in r8.get("dexFiles", []))
    if bool(startup) != (name == "startup"):
        raise SystemExit(f"Unexpected Startup Profile marker for {name}")
    print(name, apk.stat().st_size, sum(sizes), len(dex), len(profile), startup, sep="\t")

if entries["plain"][0] != entries["baseline"][0] or entries["plain"][1] == entries["baseline"][1]:
    raise SystemExit("Expected identical DEX and a changed baseline profile")
if entries["r8"][0] == entries["startup"][0]:
    raise SystemExit("Expected the Startup Profile to change primary DEX")
