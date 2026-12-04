#!/usr/bin/env python3
"""Tiny in-memory collaboration server for the NoteFlow demo.

No third-party packages are required. Start with:

    python collab_server.py

The Android emulator uses http://10.0.2.2:8080. A physical device should use
the host machine's LAN IP, e.g. http://192.168.1.20:8080.
"""

from __future__ import annotations

import json
import os
import random
import threading
import time
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

HOST = os.environ.get("HOST", "0.0.0.0")
PORT = int(os.environ.get("PORT", "8080"))
ROOM_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

LOCK = threading.RLock()
ROOMS: dict[str, dict] = {}


def now_ms() -> int:
    return int(time.time() * 1000)


def iso_now() -> str:
    return datetime.now(timezone.utc).isoformat()


def new_room_code() -> str:
    while True:
        code = "".join(random.choice(ROOM_ALPHABET) for _ in range(6))
        if code not in ROOMS:
            return code


def new_id(prefix: str) -> str:
    return f"{prefix}_{int(time.time() * 1000)}_{random.randint(100, 999)}"


def snapshot(room: dict) -> dict:
    todos = room["todos"]
    total = len(todos)
    completed = sum(1 for todo in todos if todo["completed"])
    percent = 0 if total == 0 else completed * 100 // total
    return {
        "roomCode": room["code"],
        "revision": room["revision"],
        "updatedAt": room["updatedAt"],
        "members": sorted(
            room["members"].values(),
            key=lambda member: member["joinedAt"],
        ),
        "todos": todos,
        "progress": {
            "total": total,
            "completed": completed,
            "percent": percent,
            "label": f"已完成 {completed} / {total}",
        },
    }


def touch_room(room: dict) -> None:
    room["revision"] += 1
    room["updatedAt"] = now_ms()


def find_room(code: str) -> dict | None:
    return ROOMS.get((code or "").strip().upper())


def add_member(room: dict, name: str) -> dict:
    member = {
        "id": new_id("member"),
        "name": (name or "访客").strip()[:32] or "访客",
        "joinedAt": now_ms(),
        "lastSeen": now_ms(),
    }
    room["members"][member["id"]] = member
    touch_room(room)
    return member


class Handler(BaseHTTPRequestHandler):
    server_version = "NoteFlowCollab/1.0"

    def log_message(self, fmt: str, *args) -> None:  # noqa: A003
        print(f"[collab] {self.address_string()} {fmt % args}")

    def _json(self, status: int, payload: dict) -> None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET,POST,PATCH,OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.end_headers()
        self.wfile.write(body)

    def _error(self, status: int, message: str) -> None:
        self._json(status, {"error": message})

    def _body(self) -> dict:
        length = int(self.headers.get("Content-Length", "0") or "0")
        if length <= 0 or length > 1_000_000:
            return {}
        raw = self.rfile.read(length)
        try:
            value = json.loads(raw)
            return value if isinstance(value, dict) else {}
        except json.JSONDecodeError:
            return {}

    def _parts(self) -> list[str]:
        return [part for part in urlparse(self.path).path.split("/") if part]

    def do_OPTIONS(self) -> None:  # noqa: N802
        self.send_response(204)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET,POST,PATCH,OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.end_headers()

    def do_GET(self) -> None:  # noqa: N802
        parts = self._parts()
        if parts == ["health"]:
            self._json(200, {"ok": True, "time": iso_now()})
            return
        if len(parts) != 2 or parts[0] != "rooms":
            self._error(404, "not found")
            return

        with LOCK:
            room = find_room(parts[1])
            if room is None:
                self._error(404, "room not found")
                return
            query = parse_qs(urlparse(self.path).query)
            member_id = (query.get("memberId") or [""])[0]
            member = room["members"].get(member_id)
            if member:
                member["lastSeen"] = now_ms()
            self._json(200, snapshot(room))

    def do_POST(self) -> None:  # noqa: N802
        parts = self._parts()
        body = self._body()

        if parts == ["rooms"]:
            name = str(body.get("memberName", "我"))
            with LOCK:
                code = new_room_code()
                room = {
                    "code": code,
                    "revision": 1,
                    "updatedAt": now_ms(),
                    "members": {},
                    "todos": [],
                }
                member = add_member(room, name)
                ROOMS[code] = room
                self._json(200, {"member": member, **snapshot(room)})
            return

        if len(parts) == 3 and parts[0] == "rooms" and parts[2] == "join":
            with LOCK:
                room = find_room(parts[1])
                if room is None:
                    self._error(404, "room not found")
                    return
                member = add_member(room, str(body.get("memberName", "访客")))
                self._json(200, {"member": member, **snapshot(room)})
            return

        if len(parts) == 3 and parts[0] == "rooms" and parts[2] == "leave":
            with LOCK:
                room = find_room(parts[1])
                if room is None:
                    self._json(200, {"ok": True})
                    return
                member_id = str(body.get("memberId", ""))
                if member_id in room["members"]:
                    del room["members"][member_id]
                    touch_room(room)
                self._json(200, {"ok": True})
            return

        if len(parts) == 3 and parts[0] == "rooms" and parts[2] == "todos":
            title = str(body.get("title", "")).strip()[:120]
            if not title:
                self._error(400, "title is required")
                return
            with LOCK:
                room = find_room(parts[1])
                if room is None:
                    self._error(404, "room not found")
                    return
                member_id = str(body.get("memberId", ""))
                member = room["members"].get(member_id)
                if member:
                    member["lastSeen"] = now_ms()
                todo = {
                    "id": new_id("todo"),
                    "title": title,
                    "completed": False,
                    "createdBy": member["name"] if member else "访客",
                    "updatedAt": now_ms(),
                }
                room["todos"].append(todo)
                touch_room(room)
                self._json(200, snapshot(room))
            return

        self._error(404, "not found")

    def do_PATCH(self) -> None:  # noqa: N802
        parts = self._parts()
        if len(parts) != 4 or parts[0] != "rooms" or parts[2] != "todos":
            self._error(404, "not found")
            return
        body = self._body()
        with LOCK:
            room = find_room(parts[1])
            if room is None:
                self._error(404, "room not found")
                return
            todo = next((item for item in room["todos"] if item["id"] == parts[3]), None)
            if todo is None:
                self._error(404, "todo not found")
                return
            if "completed" in body:
                todo["completed"] = bool(body["completed"])
            if "title" in body:
                title = str(body["title"]).strip()[:120]
                if not title:
                    self._error(400, "title is required")
                    return
                todo["title"] = title
            member_id = str(body.get("memberId", ""))
            member = room["members"].get(member_id)
            if member:
                member["lastSeen"] = now_ms()
            todo["updatedAt"] = now_ms()
            touch_room(room)
            self._json(200, snapshot(room))


def main() -> None:
    print(f"NoteFlow collaboration server on http://{HOST}:{PORT}")
    print("Android emulator base URL: http://10.0.2.2:8080")
    ThreadingHTTPServer((HOST, PORT), Handler).serve_forever()


if __name__ == "__main__":
    main()
