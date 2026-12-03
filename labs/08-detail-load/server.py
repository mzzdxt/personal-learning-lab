from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlsplit
import json
import sys
import time


PAYLOAD = json.dumps({
    "related": [{"id": i, "body": f"Fixed detail fixture item {i:04}"} for i in range(8_000)],
    "title": "detail-59999",
}, separators=(",", ":")).encode()


class Endpoint(BaseHTTPRequestHandler):
    def do_GET(self):
        request = urlsplit(self.path)
        query = parse_qs(request.query)
        delay = query.get("delay", [""])[0]
        token = query.get("token", [""])[0]
        if request.path != "/detail" or delay not in {"20", "160"} or not token.isascii() or not token:
            self.send_error(400)
            return
        time.sleep(int(delay) / 1000)
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(PAYLOAD)))
        self.end_headers()
        self.wfile.write(PAYLOAD)
        print(json.dumps({"token": token, "delay_ms": int(delay), "bytes": len(PAYLOAD)}), flush=True)

    def log_message(self, _format, *args):
        pass


with ThreadingHTTPServer(("127.0.0.1", 0), Endpoint) as server:
    Path(sys.argv[1]).write_text(str(server.server_port))
    server.serve_forever()
