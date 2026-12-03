#!/usr/bin/env python3
import argparse
from dataclasses import dataclass
from pathlib import Path


@dataclass(frozen=True)
class Event:
    pid: int
    tid: int
    elapsed_ns: int

    @property
    def is_main(self):
        return self.pid == self.tid


def read_events(log_file):
    events = {}
    for line in log_file.read_text().splitlines():
        values = dict(field.split("=", 1) for field in line.split())
        name = values["event"]
        if name in events:
            raise SystemExit(f"{log_file.name}: repeated event {name}")
        events[name] = Event(*(int(values[key]) for key in ("pid", "tid", "elapsed_ns")))
    return events


def require(condition, scenario, message):
    if not condition:
        raise SystemExit(f"{scenario}: {message}")


def measure(directory, scenario):
    events = read_events(directory / f"{scenario}.log")
    required = {"bind_request", "service_bound", "client_connected", "client_call",
                "client_return", "server_enter", "server_exit"}
    if scenario.endswith("_async"):
        required.add("client_callback")
    require(required <= events.keys(), scenario, f"Missing events: {sorted(required - events.keys())}")

    client = events["client_call"]
    server = events["server_enter"]
    returned = events["client_return"]
    done = events["server_exit"]
    connected = events["client_connected"]
    bound = events["service_bound"]
    remote = scenario.startswith("remote_")
    require(connected.is_main and connected.pid == client.pid, scenario, "Service connection thread changed")
    require(events["bind_request"].elapsed_ns <= bound.elapsed_ns <= connected.elapsed_ns <= client.elapsed_ns,
            scenario, "Bind and invocation events ran out of order")
    require(bound.is_main and bound.pid == server.pid, scenario, "onBind must run on server main")
    require(not client.is_main, scenario, "Client call ran on main thread")
    require((client.pid != server.pid) == remote, scenario, "Unexpected service process")
    if remote:
        require(not server.is_main, scenario, "Remote AIDL call ran on service main")
    else:
        require(client.tid == server.tid, scenario, "Local call changed threads")

    if scenario == "remote_async":
        require(returned.elapsed_ns < done.elapsed_ns, scenario, "Did not observe return before remote completion")
    else:
        require(done.elapsed_ns <= returned.elapsed_ns, scenario, "Call returned before service completed")

    if scenario.endswith("_async"):
        callback = events["client_callback"]
        require(callback.pid == client.pid and callback.elapsed_ns >= done.elapsed_ns,
                scenario, "Callback did not follow work in the client process")
    callback_ms = "--"
    if "client_callback" in events:
        callback_ms = f"{(events['client_callback'].elapsed_ns - client.elapsed_ns) / 1e6:.2f}"
    print(scenario, client.pid, client.tid, server.pid, server.tid,
          f"{(returned.elapsed_ns - client.elapsed_ns) / 1e6:.2f}",
          f"{(done.elapsed_ns - client.elapsed_ns) / 1e6:.2f}", callback_ms, sep="\t")


def main():
    parser = argparse.ArgumentParser(description="Check the Binder experiment on the device's monotonic clock.")
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()
    print("scenario\tclient_pid\tclient_tid\tserver_pid\tserver_tid\treturn_ms\twork_done_ms\tcallback_ms")
    for scenario in ("local_sync", "remote_sync", "remote_async", "local_async"):
        measure(args.directory, scenario)


if __name__ == "__main__":
    main()
