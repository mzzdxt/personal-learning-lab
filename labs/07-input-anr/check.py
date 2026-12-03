#!/usr/bin/env python3
import csv
from pathlib import Path
import re
import sys


directory = Path(sys.argv[1])
for scenario in ("lock", "binder", "worker"):
    events = {
        event["event"]: event for event in
        [dict(field.split("=", 1) for field in line.split())
         for line in (directory / f"{scenario}.events.log").read_text().splitlines()]
    }
    caller = events["blocking"]
    if (caller["pid"] != caller["tid"]) != (scenario == "worker"):
        raise SystemExit(f"Unexpected blocking thread in {scenario}")
    with (directory / f"{scenario}.states.csv").open() as source:
        rows = list(csv.DictReader(source))
    expected_slice = {"lock": "WaitForMonitor", "binder": "BinderOnMain", "worker": "BinderOnWorker"}[scenario]
    expected = [row for row in rows if row["name"] == f"FeedAnr/{expected_slice}"]
    if not expected or any(row["pid"] != caller["pid"] or row["tid"] != caller["tid"] for row in expected):
        raise SystemExit(f"Missing measured caller slice for {scenario}")
    if scenario in {"binder", "worker"}:
        with (directory / f"{scenario}.binder.csv").open() as source:
            transactions = list(csv.DictReader(source))
        peer = events["remote_enter"]
        if not any(
            txn["client_pid"] == caller["pid"] and txn["client_tid"] == caller["tid"]
            and txn["server_pid"] == peer["pid"] and txn["server_tid"] == peer["tid"]
            for txn in transactions
        ):
            raise SystemExit(f"No matching synchronous transaction in {scenario}")
    if scenario == "worker":
        if not (int(caller["uptime_ms"]) < int(events["input_delivered"]["uptime_ms"]) < int(events["finished"]["uptime_ms"])):
            raise SystemExit("Input did not arrive while the worker was blocked")
        print("worker: input arrived while remote work remained in progress")
        continue
    if not (directory / f"{scenario}.system.log").read_text().strip():
        raise SystemExit(f"Missing system input timeout for {scenario}")
    dump = (directory / f"{scenario}.anr.txt").read_text(errors="replace")
    _, requester = dump.split(f"----- pid {caller['pid']} at ", 1)
    primary = requester.split("----- end ", 1)[0]
    header = re.search(r'^"main"[^\n]*\n(?:[ \t][^\n]*\n)*', primary, re.MULTILINE)
    if header is None:
        raise SystemExit(f"Missing main stack for {scenario}")
    main = header.group()
    if scenario == "lock" and "waiting to lock" not in main:
        raise SystemExit("Main stack did not show the monitor wait")
    if scenario == "binder" and "BinderProxy.transact" not in main:
        raise SystemExit("Main stack did not show BinderProxy")
    (directory / f"{scenario}.main-stack.txt").write_text(main.strip() + "\n")
    print(f"{scenario}: input timeout confirmed; main stack matches the experiment")
