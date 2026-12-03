from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
import re
import sys
from urllib.parse import parse_qs, urlsplit


class RefreshServer(BaseHTTPRequestHandler):
    def do_GET(self):
        url = urlsplit(self.path)
        query = parse_qs(url.query)
        token, = query.get("token", [""])
        ids = query.get("ids", [""])[0].split(",")
        if url.path != "/refresh" or not re.fullmatch(r"[a-zA-Z0-9-]+", token) or any(
            item not in {"1", "2", "3", "4"} for item in ids
        ):
            self.send_error(400)
            return
        payload = "".join(f"item-{item}\n" for item in ids).encode("ascii")
        self.send_response(200)
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)
        print(json.dumps({"token": token, "ids": ids, "body_bytes": len(payload)}), flush=True)

    def log_message(self, *args):
        pass


with ThreadingHTTPServer(("127.0.0.1", 0), RefreshServer) as server:
    Path(sys.argv[1]).write_text(f"{server.server_port}\n")
    server.serve_forever()
