#!/usr/bin/env bash
set -euo pipefail

APK="app/build/outputs/apk/debug/app-debug.apk"
test -s "$APK"

adb logcat -c
adb install -r "$APK"

# Create a deterministic 700x700 MAP fixture matching the original 52+12-byte layout.
python3 - <<'PY'
import struct
width = height = 700
title = b"SMOKE_MAP"
header = struct.pack("<HHB16sd23s", width, height, len(title),
                     title.ljust(16, b"\0"), 0.0, b"\0" * 23)
assert len(header) == 52
data = bytearray(header + b"\0" * (width * height * 12))

def offset(x, y):
    return 52 + (x * height + y) * 12

struct.pack_into("<H", data, offset(290, 618), 0x8000)
data[offset(289, 620) + 6] = 0x81
data[offset(289, 620) + 7] = 0x00

with open("/tmp/mir2-map0.map", "wb") as f:
    f.write(data)
PY

adb shell mkdir -p /sdcard/mir2/Map
adb push /tmp/mir2-map0.map /sdcard/mir2/Map/0.map
adb shell appops set com.dongyi.mir2 MANAGE_EXTERNAL_STORAGE allow
adb shell am start -n com.dongyi.mir2/.MainActivity
sleep 8

adb logcat -d -s Mir2LocalServer:I Mir2LocalClient:I AndroidRuntime:E > emulator-smoke.log
echo "=== APP PROCESS ==="
adb shell pidof com.dongyi.mir2 || true
echo "=== LOCAL SOCKETS ==="
adb shell ss -ltn || true
echo "=== STARTUP LOG ==="
cat emulator-smoke.log

adb forward tcp:17666 tcp:17666
if ! python3 - <<'PY'
import json
import socket
import uuid

def request(action, data=None, allow_error=False):
    payload = json.dumps({"action": action, "data": data or {}}, separators=(",", ":"))
    with socket.create_connection(("127.0.0.1", 17666), timeout=5) as sock:
        sock.sendall((payload + "\n").encode("utf-8"))
        stream = sock.makefile("r", encoding="utf-8")
        line = stream.readline()
        if not line:
            raise RuntimeError(f"{action}: server closed TCP connection without a response")
        response = json.loads(line)
    if not response.get("ok") and not allow_error:
        raise RuntimeError(f"{action} failed: {response}")
    return response

pong = request("ping")
assert pong["data"]["status"] == "pong", pong

username = "smoke_" + uuid.uuid4().hex[:10]
password = "SmokePass_2026"
registered = request("register", {"username": username, "password": password})
login = request("login", {"username": username, "password": password})
session = login["data"]["sessionId"]
created = request("create_character", {
    "sessionId": session, "name": "S" + uuid.uuid4().hex[:8], "job": 0
})["data"]
chars = request("list_characters", {"sessionId": session})["data"]["characters"]
assert any(c["id"] == created["id"] for c in chars), chars
selected = request("select_character", {
    "sessionId": session, "characterId": created["id"]
})["data"]
assert [selected["x"], selected["y"]] == [289, 618], selected

blocked = request("move", {"sessionId": session, "direction": 2}, allow_error=True)
assert not blocked["ok"] and "不可通行" in blocked["error"], blocked
walked = request("move", {"sessionId": session, "direction": 4})["data"]
assert [walked["x"], walked["y"]] == [289, 619], walked
assert walked["collisionReady"] is True
assert walked["movementModel"] == "delphi-map-grid"
closed_door = request("move", {"sessionId": session, "direction": 4}, allow_error=True)
assert not closed_door["ok"] and "不可通行" in closed_door["error"], closed_door

print("SOCKET_MAP_COLLISION_FLOW_OK", json.dumps({
    "accountId": registered["data"]["accountId"],
    "characterId": created["id"],
    "spawn": [selected["x"], selected["y"]],
    "walked": [walked["x"], walked["y"]],
    "blockedCellRejected": True,
    "closedDoorRejected": True
}))
PY
then
  adb logcat -d -s Mir2LocalServer:I Mir2LocalClient:I AndroidRuntime:E > emulator-smoke.log
  echo "=== FAILURE LOG ==="
  cat emulator-smoke.log
  exit 1
fi

adb logcat -d -s Mir2LocalServer:I Mir2LocalClient:I AndroidRuntime:E > emulator-smoke.log
adb shell screencap -p /sdcard/mir2-emulator-smoke.png
adb pull /sdcard/mir2-emulator-smoke.png emulator-smoke.png

grep -q "MAP_LOADED map=0 size=700x700" emulator-smoke.log
grep -q "LISTENING 127.0.0.1:17666" emulator-smoke.log
grep -q "Socket handshake succeeded" emulator-smoke.log
! grep -q "FATAL EXCEPTION" emulator-smoke.log

echo "EMULATOR_SMOKE_OK"
