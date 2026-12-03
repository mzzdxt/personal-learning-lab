#!/usr/bin/env python3
import argparse
from pathlib import Path


APP = "dev.learninglab.framework"


def read_processes(path):
    rows = [line.split() for line in path.read_text().splitlines()[1:]]
    return {int(pid): (int(ppid), name) for pid, ppid, name in rows}


def find_process(processes, name):
    matching = [pid for pid, (_, entry) in processes.items() if entry == name]
    if len(matching) != 1:
        raise SystemExit(f"Expected one {name} process, got {matching}")
    return matching[0]


def lineage(processes, pid):
    chain = []
    while pid in processes:
        parent, name = processes[pid]
        chain.append(f"{name}({pid})")
        pid = parent
    return " → ".join(reversed(chain))


def main():
    parser = argparse.ArgumentParser(description="Compare an app's ancestry with system_server's on the same device.")
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()
    before, first, second = [
        read_processes(args.directory / f"{scenario}.ps.txt")
        for scenario in ("before", "first", "second")
    ]
    server_pids = {find_process(snapshot, "system_server") for snapshot in (before, first, second)}
    if len(server_pids) != 1:
        raise SystemExit(f"system_server changed between samples: {sorted(server_pids)}")
    if any(name == APP for _, name in before.values()):
        raise SystemExit("Target app was already running before the first launch")
    first_pid, second_pid = find_process(first, APP), find_process(second, APP)
    if first_pid == second_pid:
        raise SystemExit("Expected a new PID after force-stop")

    print("system:", lineage(before, next(iter(server_pids))))
    print("first:", lineage(first, first_pid))
    print("second:", lineage(second, second_pid))


if __name__ == "__main__":
    main()
