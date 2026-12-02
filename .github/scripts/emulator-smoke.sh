#!/usr/bin/env bash
set -euo pipefail

APK="app/build/outputs/apk/debug/app-debug.apk"
test -s "$APK"

adb logcat -c
adb install -r "$APK"
adb shell appops set com.dongyi.mir2 MANAGE_EXTERNAL_STORAGE allow
adb shell am start -n com.dongyi.mir2/.MainActivity
sleep 8

# Forward a host TCP port to the app's loopback-only embedded server.
adb forward tcp:17666 tcp:17666
python3 - <<'PY'
import json
import socket
import uuid

def request(action, data=None):
    payload = json.dumps({"action": action, "data": data or {}}, separators=(",", ":"))
    with socket.create_connection(("127.0.0.1", 17666), timeout=5) as sock:
        sock.sendall((payload + "\n").encode("utf-8"))
        stream = sock.makefile("r", encoding="utf-8")
        response = json.loads(stream.readline())
    if not response.get("ok"):
        raise RuntimeError(f"{action} failed: {response}")
    return response["data"]

pong = request("ping")
assert pong["status"] == "pong", pong

username = "smoke_" + uuid.uuid4().hex[:10]
password = "SmokePass_2026"
registered = request("register", {"username": username, "password": password})
login = request("login", {"username": username, "password": password})
session = login["sessionId"]

created = request("create_character", {
    "sessionId": session,
    "name": "S" + uuid.uuid4().hex[:8],
    "job": 0
})
characters = request("list_characters", {"sessionId": session})["characters"]
assert any(c["id"] == created["id"] for c in characters), characters

selected = request("select_character", {
    "sessionId": session,
    "characterId": created["id"]
})
moved = request("move", {"sessionId": session, "direction": 2})
assert moved["collisionReady"] is False, moved
assert moved["x"] == selected["x"] + 1, moved

print("SOCKET_DB_FLOW_OK", json.dumps({
    "accountId": registered["accountId"],
    "characterId": created["id"],
    "position": [moved["x"], moved["y"]],
    "collisionReady": moved["collisionReady"]
}))
PY

adb logcat -d -s Mir2LocalServer:I Mir2LocalClient:I AndroidRuntime:E > emulator-smoke.log
adb shell screencap -p /sdcard/mir2-emulator-smoke.png
adb pull /sdcard/mir2-emulator-smoke.png emulator-smoke.png

grep -q "LISTENING 127.0.0.1:17666" emulator-smoke.log
grep -q "Socket handshake succeeded" emulator-smoke.log
! grep -q "FATAL EXCEPTION" emulator-smoke.log

echo "EMULATOR_SMOKE_OK"
