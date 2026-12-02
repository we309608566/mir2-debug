#!/usr/bin/env bash
set -euo pipefail

APK="app/build/outputs/apk/debug/app-debug.apk"
test -s "$APK"

adb logcat -c
adb install -r "$APK"
adb shell appops set com.dongyi.mir2 MANAGE_EXTERNAL_STORAGE allow
adb shell am start -n com.dongyi.mir2/.MainActivity
sleep 8

adb logcat -d -s Mir2LocalServer:I Mir2LocalClient:I AndroidRuntime:E > emulator-smoke.log
adb shell screencap -p /sdcard/mir2-emulator-smoke.png
adb pull /sdcard/mir2-emulator-smoke.png emulator-smoke.png

grep -q "LISTENING 127.0.0.1:17666" emulator-smoke.log
grep -q "Socket handshake succeeded" emulator-smoke.log
! grep -q "FATAL EXCEPTION" emulator-smoke.log

echo "EMULATOR_SMOKE_OK"
