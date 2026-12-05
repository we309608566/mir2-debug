#!/usr/bin/env bash
set -Eeuo pipefail

APK="artifacts/output/emulator-x64.apk"
PACKAGE="com.lommir.client.monogame.android"

capture_diagnostics() {
  adb logcat -d -v threadtime > emulator-logcat.txt 2>&1 || true
  adb shell dumpsys activity activities > emulator-activities.txt 2>&1 || true
  adb shell dumpsys window windows > emulator-windows.txt 2>&1 || true
  adb shell screencap -p /sdcard/lyo-smoke.png >/dev/null 2>&1 || true
  adb pull /sdcard/lyo-smoke.png emulator-screenshot.png >/dev/null 2>&1 || true
}
trap capture_diagnostics EXIT

test -s "$APK"
adb logcat -c
adb install -r "$APK"
adb shell am force-stop "$PACKAGE" || true
adb shell monkey -p "$PACKAGE" -c android.intent.category.LAUNCHER 1
sleep 30

if ! adb shell pidof "$PACKAGE" >/dev/null 2>&1; then
  echo "Application process is not alive after launch."
  exit 1
fi

if adb logcat -d -v threadtime | grep -E -i 'FATAL EXCEPTION|Fatal signal|SIGSEGV|Unhandled Exception|mono-rt.*(error|fatal)'; then
  echo "Fatal runtime signal found in logcat."
  exit 1
fi

echo "Application process remained alive for 30 seconds."
