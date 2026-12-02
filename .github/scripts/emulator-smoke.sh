#!/usr/bin/env bash
set -euo pipefail

APK="app/build/outputs/apk/debug/app-debug.apk"
test -s "$APK"

adb logcat -c
adb install -r "$APK"
# First launch without all-files access must proactively open Android Settings.
adb shell appops set com.dongyi.mir2 MANAGE_EXTERNAL_STORAGE ignore
adb shell am start -n com.dongyi.mir2/.MainActivity
sleep 3
adb logcat -d -s Mir2LocalServer:I Mir2LocalClient:I AndroidRuntime:E > emulator-permission.log
grep -q "ALL_FILES_ACCESS_SETTINGS_OPENED" emulator-permission.log

# Simulate enabling "Allow access to manage all files", then returning to the app.
adb shell appops set com.dongyi.mir2 MANAGE_EXTERNAL_STORAGE allow
adb shell input keyevent 4
sleep 8

adb logcat -d -s Mir2LocalServer:I Mir2LocalClient:I AndroidRuntime:E > emulator-smoke.log
grep -q "ALL_FILES_ACCESS_GRANTED_ON_RESUME" emulator-smoke.log
echo "=== APP PROCESS ==="
adb shell pidof com.dongyi.mir2 || true
echo "=== STARTUP LOG ==="
cat emulator-smoke.log

# No synthetic MAP files are generated or pushed. Movement/collision acceptance
# must use the user's original ten-year client resources on a device with /sdcard/mir2.
adb forward tcp:17666 tcp:17666
python3 - <<'PY'
import json
import socket
import uuid

def raw_request(action, data=None):
    payload = json.dumps({"action": action, "data": data or {}}, separators=(",", ":"))
    with socket.create_connection(("127.0.0.1", 17666), timeout=5) as sock:
        sock.sendall((payload + "\n").encode("utf-8"))
        line = sock.makefile("r", encoding="utf-8").readline()
        if not line:
            raise RuntimeError(f"{action}: no response")
        return json.loads(line)

def request(action, data=None):
    response = raw_request(action, data)
    if not response.get("ok"):
        raise RuntimeError(f"{action} failed: {response}")
    return response

pong = request("ping")
assert pong["data"]["status"] == "pong", pong
username = "smoke_" + uuid.uuid4().hex[:10]
password = "SmokePass_2026"
request("register", {"username": username, "password": password})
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
assert selected["id"] == created["id"], selected

# Verify that reload_map honors the requested map ID and reports the missing
# path for that ID instead of silently reloading map 0.
reload_result = raw_request("reload_map", {"mapId": "__smoke_missing__"})
assert not reload_result.get("ok"), reload_result
assert "Map/__smoke_missing__.map" in reload_result.get("error", ""), reload_result

# The clean CI emulator has no user-owned /sdcard/mir2 assets. Movement must
# therefore fail closed rather than advancing a character on an unknown map.
move_result = raw_request("move", {"sessionId": session, "direction": 2})
if not move_result.get("ok"):
    error = move_result.get("error", "")
    assert ("地图 0 未加载" in error or "不可通行" in error), move_result
    move_guard = "BLOCKED_WITHOUT_VALID_MAP"
else:
    moved = move_result["data"]
    assert moved.get("collisionReady") is True, moved
    move_guard = "ALLOWED_WITH_MAP_COLLISION_CHECK"

print("LOCAL_SOCKET_ACCOUNT_CHARACTER_FLOW_OK", json.dumps({
    "characterId": created["id"], "characterCount": len(chars),
    "selected": selected["id"], "moveGuard": move_guard
}))
PY

adb logcat -d -s Mir2LocalServer:I Mir2LocalClient:I AndroidRuntime:E > emulator-smoke.log
adb shell screencap -p /sdcard/mir2-emulator-smoke.png
adb pull /sdcard/mir2-emulator-smoke.png emulator-smoke.png
grep -q "LISTENING 127.0.0.1:17666" emulator-smoke.log
grep -q "Socket handshake succeeded" emulator-smoke.log
! grep -q "FATAL EXCEPTION" emulator-smoke.log
echo "EMULATOR_SMOKE_OK"
