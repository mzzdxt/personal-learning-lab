from collections import Counter
from pathlib import Path
import sys

from simpleperf_report_lib import ReportLib


def samples(path, build_id, symbol_dir=None):
    profiler = ReportLib()
    try:
        profiler.SetLogSeverity("error")
        if symbol_dir is not None:
            profiler.SetSymfs(str(symbol_dir))
        profiler.SetRecordFile(str(path))
        counts = Counter()
        callers = Counter()
        while profiler.GetNextSample() is not None:
            entry = profiler.GetSymbolOfCurrentSample()
            if not entry.dso_name.endswith("/libfeed_probe.so"):
                continue
            assert profiler.GetBuildIdForPath(entry.dso_name).lower() == f"0x{build_id}", entry.dso_name
            counts[entry.symbol_name] += 1
            chain = profiler.GetCallChainOfCurrentSample()
            for index in range(chain.nr):
                caller = chain.entries[index].symbol
                if caller.dso_name == entry.dso_name:
                    callers[entry.symbol_name, caller.symbol_name] += 1
                    break
        return counts, callers
    finally:
        profiler.Close()


out = Path(sys.argv[1])
build_id = (out / "build-id.txt").read_text().strip()
digests = set()
print("mode\tbatches\tmedian_ms\tlibrary_samples\tlargest_symbol\tlargest_symbol_samples\tlookup_scan_samples")
for mode, largest in (("scan", "feed_lookup_scan"), ("index", "feed_score")):
    log = [dict(item.split("=", 1) for item in line.split())
           for line in (out / f"{mode}.app.log").read_text().splitlines()]
    assert [row["event"] for row in log] == ["ready", "done"], log
    digests.update(row["digest"] for row in log)
    raw, _ = samples(out / f"{mode}.perf.data", build_id)
    symbols, callers = samples(out / f"{mode}.perf.data", build_id, out / "symbols")
    assert sum(raw.values()) == sum(symbols.values()) and sum(symbols.values()) >= 100, (raw, symbols)
    assert largest not in raw and symbols.most_common(1)[0][0] == largest, (raw, symbols)
    assert any(caller.endswith("_nativeRank") for _, caller in callers), callers
    if mode == "index":
        assert not symbols["feed_lookup_scan"], symbols
    for name, counts in (("raw", raw), ("symbolized", symbols)):
        (out / f"{mode}.{name}.tsv").write_text(
            "".join(f"{symbol}\t{count}\n" for symbol, count in counts.most_common())
        )
    (out / f"{mode}.callers.tsv").write_text(
        "".join(f"{symbol}\t{caller}\t{count}\n" for (symbol, caller), count in callers.most_common())
    )
    print(mode, log[-1]["batches"], round(int(log[-1]["median_ns"]) / 1e6, 3),
          sum(symbols.values()), largest, symbols[largest], symbols["feed_lookup_scan"], sep="\t")
assert len(digests) == 1, digests
