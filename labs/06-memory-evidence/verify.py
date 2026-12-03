#!/usr/bin/env python3
from pathlib import Path
import sys


WIDTHS = {4: 1, 5: 2, 6: 4, 7: 8, 8: 1, 9: 2, 10: 4, 11: 8}
ROOTS = {0xff: (1, 0), 1: (2, 0), 2: (1, 8), 3: (1, 8), 4: (1, 4),
         5: (1, 0), 6: (1, 4), 7: (1, 0), 8: (1, 8)}


class Heap:
    """Read the records needed to prove the synthetic payload's static reference."""

    def __init__(self, path):
        self.data = memoryview(path.read_bytes())
        self.offset = self.data.obj.index(b"\x00") + 1
        self.id_size = self.number(4)
        if self.id_size not in (4, 8):
            raise ValueError(f"Invalid HPROF object ID width: {self.id_size}")
        self.skip(8)
        self.text = {}
        self.classes = {}
        self.instance_classes = {}
        self.static_refs = {}
        self.read_records()

    def skip(self, width):
        if self.offset + width > len(self.data):
            raise ValueError("Truncated HPROF record")
        self.offset += width

    def number(self, width):
        start = self.offset
        self.skip(width)
        return int.from_bytes(self.data[start:self.offset], "big")

    def obj(self):
        return self.number(self.id_size)

    def read_records(self):
        while self.offset < len(self.data):
            tag = self.number(1)
            self.skip(4)
            length = self.number(4)
            end = self.offset + length
            if tag == 1:
                key = self.obj()
                self.text[key] = bytes(self.data[self.offset:end]).decode("utf-8", errors="replace")
                self.skip(end - self.offset)
            elif tag == 2:
                _, class_id, _, name_id = (self.number(4), self.obj(), self.number(4), self.obj())
                self.classes[class_id] = name_id
            elif tag in (0x0c, 0x1c):
                while self.offset < end:
                    self.read_heap_entry()
            else:
                self.skip(length)
            if self.offset != end:
                raise ValueError(f"HPROF record 0x{tag:02x} length mismatch")

    def field(self, kind):
        return self.obj() if kind == 2 else self.number(WIDTHS[kind])

    def read_class(self):
        owner = self.obj()
        self.skip(4 + 6 * self.id_size + 4)
        for _ in range(self.number(2)):
            self.skip(2)
            self.field(self.number(1))
        for _ in range(self.number(2)):
            name_id = self.obj()
            kind = self.number(1)
            value = self.field(kind)
            if kind == 2:
                self.static_refs[owner, name_id] = value
        self.skip(self.number(2) * (self.id_size + 1))

    def read_heap_entry(self):
        tag = self.number(1)
        if tag in ROOTS:
            ids, tail = ROOTS[tag]
            self.skip(ids * self.id_size + tail)
        elif tag == 0x20:
            self.read_class()
        elif tag == 0x21:
            obj = self.obj()
            self.skip(4)
            self.instance_classes[obj] = self.obj()
            self.skip(self.number(4))
        elif tag == 0x22:
            self.skip(self.id_size + 4)
            elements = self.number(4)
            self.skip((elements + 1) * self.id_size)
        elif tag == 0x23:
            self.skip(self.id_size + 4)
            elements = self.number(4)
            self.skip(elements * WIDTHS[self.number(1)])
        else:
            raise ValueError(f"Unrecognized standard HPROF heap tag 0x{tag:02x}")

    def named(self, class_id):
        return self.text.get(self.classes.get(class_id), "").replace("/", ".")

    def fixture(self):
        instances = {obj for obj, cls in self.instance_classes.items()
                     if self.named(cls).endswith(".FeedRetainedPayload")}
        pinned = any(value in instances for (owner, name), value in self.static_refs.items()
                     if self.named(owner).endswith(".MemoryProbeActivity") and self.text.get(name) == "retained")
        return len(instances), pinned


directory = Path(sys.argv[1])


def log(mode):
    return dict(part.split("=", 1) for part in (directory / f"{mode}.log").read_text().split())


print("experiment\tmode\tmetric1\tmetric2\tmetric3")
for case, expected in (("retain", True), ("release", False)):
    observed = log(case)["witness_alive"] == "true"
    count, static = Heap(directory / f"{case}.hprof").fixture()
    if (observed, count, static) != (expected, int(expected), expected):
        raise SystemExit(f"Heap evidence did not match the expected reference in {case}: {observed}, {count}, {static}")
    print("retention", case, f"witness_alive={observed}", f"instances={count}", f"static_reference={static}", sep="\t")

allocated, reused = log("allocate"), log("reuse")
if allocated["checksum"] != reused["checksum"] or int(allocated["allocated_bytes"]) <= int(reused["allocated_bytes"]):
    raise SystemExit("Allocation control did not preserve results and reduce allocated bytes")
for case, evidence in (("allocate", allocated), ("reuse", reused)):
    print("allocation", case, *(f"{metric}={evidence[metric]}" for metric in ("allocated_bytes", "gc_count", "checksum")), sep="\t")

for case, expect in (("unbounded", (12, 12 * 1024 * 1024, 0)), ("bounded", (4, 4 * 1024 * 1024, 8))):
    evidence = log(case)
    metrics = ("entries", "owned_bytes", "evictions")
    if tuple(int(evidence[metric]) for metric in metrics) != expect:
        raise SystemExit(f"Unexpected cache accounting in {case}")
    print("bitmap", case, *(f"{metric}={evidence[metric]}" for metric in metrics), sep="\t")
