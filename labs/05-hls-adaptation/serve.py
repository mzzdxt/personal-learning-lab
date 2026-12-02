"""Serve the generated HLS fixture on loopback with a configurable media transfer rate."""

import argparse
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import time
from urllib.parse import urlsplit

ROOT = Path(__file__).resolve().parent / "out"
DEFAULT_RATE_KBPS = 6000


class HlsHandler(SimpleHTTPRequestHandler):
    extensions_map = {
        **SimpleHTTPRequestHandler.extensions_map,
        ".m3u8": "application/vnd.apple.mpegurl",
        ".ts": "video/mp2t",
    }

    def copyfile(self, source, outputfile):
        path = urlsplit(self.path).path
        if not path.endswith(".ts"):
            return super().copyfile(source, outputfile)

        rate = read_rate()
        started = time.monotonic()
        total = 0
        result = "done"
        try:
            while block := source.read(4096):
                scheduled = started + (total + len(block)) * 8 / (rate * 1000)
                delay = scheduled - time.monotonic()
                if delay > 0:
                    time.sleep(delay)
                outputfile.write(block)
                total += len(block)
        except (BrokenPipeError, ConnectionResetError):
            result = "closed"
        finally:
            elapsed_ms = (time.monotonic() - started) * 1000
            print(
                f"segment={path} cap_kbps={rate} bytes={total} "
                f"elapsed_ms={elapsed_ms:.0f} result={result}",
                flush=True,
            )


def read_rate():
    try:
        rate = int((ROOT / "rate-kbps").read_text().strip())
        return rate if rate > 0 else DEFAULT_RATE_KBPS
    except (FileNotFoundError, ValueError):
        return DEFAULT_RATE_KBPS


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8765)
    args = parser.parse_args()
    if not (ROOT / "master.m3u8").is_file():
        parser.error("run labs/05-hls-adaptation/run.sh first")
    handler = partial(HlsHandler, directory=ROOT)
    with ThreadingHTTPServer(("127.0.0.1", args.port), handler) as server:
        print(f"HLS playlist: http://127.0.0.1:{args.port}/master.m3u8", flush=True)
        server.serve_forever()


if __name__ == "__main__":
    main()
