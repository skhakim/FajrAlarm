#!/usr/bin/env bash
# Launches the app on the emulator (debug + release builds) and prints any crash.
PKG=com.fajralarm
run() {
  local label="$1" apk="$2"
  echo; echo "################ $label ($apk) ################"
  adb uninstall $PKG >/dev/null 2>&1
  adb install -r "$apk" || { echo "INSTALL FAILED"; return; }
  adb logcat -c
  echo "--- cold start, no permissions granted"
  adb shell am start -W -n $PKG/.MainActivity
  sleep 12
  echo "pid after 12s: [$(adb shell pidof $PKG)]"
  echo "--- cold start, permissions + location granted"
  adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
  adb emu geo fix -74.0060 40.7128
  adb shell am force-stop $PKG
  adb shell am start -W -n $PKG/.MainActivity
  sleep 15
  echo "pid after 15s: [$(adb shell pidof $PKG)]"
  echo "--- tap 'Test an alarm now' (starts ring service + ring screen)"
  for i in 1 2 3 4 5; do adb shell input swipe 540 1800 540 600 200; done
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
  B=$(grep -o 'text="Test an alarm now"[^>]*bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' ui.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
  echo "button bounds: $B"
  if [ -n "$B" ]; then
    X=$(echo "$B" | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1 \3/' | awk '{print int(($1+$2)/2)}')
    Y=$(echo "$B" | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\2 \4/' | awk '{print int(($1+$2)/2)}')
    adb shell input tap "$X" "$Y"
  fi
  sleep 10
  echo "pid after ring: [$(adb shell pidof $PKG)]"
  adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" | head -2
  echo "--- crash buffer"
  adb logcat -d -b crash
  echo "--- AndroidRuntime / fatal lines"
  adb logcat -d | grep -E -A25 "FATAL EXCEPTION" | head -120
  adb logcat -d | grep -E "ForegroundService|SecurityException|ANR in" | head -20
}
run debug   "$(find apks -name '*debug*.apk'   | head -1)"
run release "$(find apks -name '*release*.apk' | head -1)"
