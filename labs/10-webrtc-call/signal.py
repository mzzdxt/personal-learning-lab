"""Two-person WebRTC signaling for a local lab. Media travels separately."""

import argparse
from collections import deque
from dataclasses import dataclass, field
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
import re
from threading import Lock
from time import monotonic
from urllib.parse import parse_qs, urlsplit
from uuid import uuid4


@dataclass
class Peer:
    token: str
    room: str
    events: deque = field(default_factory=deque)
    next_id: int = 1
    seen_at: float = field(default_factory=monotonic)

    def post(self, message):
        if len(self.events) >= 512:
            raise RequestError(HTTPStatus.CONFLICT, "peer is not polling")
        self.events.append(dict(message, seq=self.next_id))
        self.next_id += 1


class RequestError(Exception):
    def __init__(self, status, detail):
        super().__init__(detail)
        self.status = status


class Rooms:
    def __init__(self, turn=None):
        self.turn = turn
        self.lock = Lock()
        self.rooms = {}
        self.peers = {}

    def prune(self):
        now = monotonic()
        for peer in list(self.peers.values()):
            if now - peer.seen_at > 60:
                self.leave(peer)

    def join(self, room, use_relay):
        if not isinstance(room, str) or not re.fullmatch(r"[A-Za-z0-9_-]{1,32}", room):
            raise RequestError(HTTPStatus.BAD_REQUEST, "use 1–32 ASCII letters, digits, _ or -")
        if use_relay and self.turn is None:
            raise RequestError(HTTPStatus.BAD_REQUEST, "TURN is not configured on this signaling server")
        members = self.rooms.setdefault(room, [])
        if len(members) == 2:
            raise RequestError(HTTPStatus.CONFLICT, "room already has two peers")
        peer = Peer(uuid4().hex, room)
        members.append(peer)
        self.peers[peer.token] = peer
        if len(members) == 2:
            members[0].post({"type": "ready"})
        role = "offerer" if len(members) == 1 else "answerer"
        print(f"room={room} event=join role={role}", flush=True)
        result = {"token": peer.token, "role": role}
        if use_relay:
            result["turn"] = self.turn
        return result

    def find(self, token):
        peer = self.peers.get(token)
        if peer is None:
            raise RequestError(HTTPStatus.GONE, "session ended; join again")
        peer.seen_at = monotonic()
        return peer

    def leave(self, peer):
        self.peers.pop(peer.token, None)
        members = self.rooms.get(peer.room, [])
        if peer in members:
            self.rooms.pop(peer.room)
            for remaining in members:
                if remaining is not peer:
                    remaining.events.clear()
                    remaining.post({"type": "hangup"})
            print(f"room={peer.room} event=leave", flush=True)
        return {"ok": True}

    def send(self, peer, message):
        members = self.rooms.get(peer.room, [])
        others = [member for member in members if member is not peer]
        if peer not in members or len(others) != 1:
            raise RequestError(HTTPStatus.CONFLICT, "the other endpoint left")
        if not isinstance(message, dict) or message.get("type") not in {"offer", "answer", "ice"}:
            raise RequestError(HTTPStatus.BAD_REQUEST, "unknown signal type")
        others[0].post(message)
        print(f"room={peer.room} event={message['type']}", flush=True)
        return {"ok": True}

    def poll(self, peer, after):
        while peer.events and peer.events[0]["seq"] <= after:
            peer.events.popleft()
        return {"events": list(peer.events)[:128]}


class Handler(BaseHTTPRequestHandler):
    rooms = Rooms()

    def do_GET(self):
        self.dispatch()

    def do_POST(self):
        self.dispatch()

    def dispatch(self):
        request = urlsplit(self.path)
        try:
            data = self.read_json() if self.command == "POST" else None
            with self.rooms.lock:
                self.rooms.prune()
                if self.command == "GET" and request.path == "/health":
                    response = {"ok": True}
                elif self.command == "GET" and request.path == "/events":
                    query = parse_qs(request.query)
                    peer = self.rooms.find(query.get("token", [""])[0])
                    after = int(query.get("after", ["0"])[0])
                    response = self.rooms.poll(peer, after)
                elif self.command == "POST" and request.path in {"/join", "/signal", "/leave"}:
                    if request.path == "/join":
                        response = self.rooms.join(data.get("room"), data.get("relay") is True)
                    else:
                        peer = self.rooms.find(data.get("token", ""))
                        response = (self.rooms.leave(peer) if request.path == "/leave"
                                    else self.rooms.send(peer, data.get("message")))
                else:
                    raise RequestError(HTTPStatus.NOT_FOUND, "unknown endpoint")
            self.reply(HTTPStatus.OK, response)
        except RequestError as error:
            self.reply(error.status, {"error": str(error)})
        except (TypeError, ValueError, UnicodeError):
            self.reply(HTTPStatus.BAD_REQUEST, {"error": "invalid request"})

    def read_json(self):
        size = int(self.headers.get("Content-Length", "0"))
        if not 0 < size <= 65536:
            raise RequestError(HTTPStatus.BAD_REQUEST, "invalid message size")
        data = json.loads(self.rfile.read(size))
        if not isinstance(data, dict):
            raise ValueError("expected JSON object")
        return data

    def reply(self, status, payload):
        body = json.dumps(payload).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        try:
            self.wfile.write(body)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def log_message(self, *_):
        pass


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8766)
    parser.add_argument("--turn-url", help="TURN URL reachable from both Android devices")
    args = parser.parse_args()
    if args.turn_url:
        password = os.environ.get("MEDIA_LAB_TURN_PASSWORD")
        if not password or not args.turn_url.startswith(("turn:", "turns:")):
            parser.error("set MEDIA_LAB_TURN_PASSWORD and provide a turn: or turns: URL")
        Handler.rooms = Rooms({
            "url": args.turn_url,
            "username": os.environ.get("MEDIA_LAB_TURN_USER", "media-lab"),
            "password": password,
        })
    with ThreadingHTTPServer(("127.0.0.1", args.port), Handler) as server:
        print(f"signaling=http://127.0.0.1:{args.port}", flush=True)
        server.serve_forever()


if __name__ == "__main__":
    main()
