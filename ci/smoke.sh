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
  echo "--- ring screen + service (what the Test button does)"
  adb shell am start-foreground-service -n $PKG/.alarm.RingService -a com.fajralarm.START --ez test true --es plan_date "" --ei index 0 --ei total 1
  adb shell am start -n $PKG/.alarm.RingActivity --ez test true
  sleep 10
  echo "pid after ring: [$(adb shell pidof $PKG)]"
  echo "--- crash buffer"
  adb logcat -d -b crash
  echo "--- AndroidRuntime / fatal lines"
  adb logcat -d | grep -E -A25 "FATAL EXCEPTION" | head -120
  adb logcat -d | grep -E "ForegroundService|SecurityException|ANR in" | head -20
}
run debug   "$(find apks -name '*debug*.apk'   | head -1)"
run release "$(find apks -name '*release*.apk' | head -1)"
