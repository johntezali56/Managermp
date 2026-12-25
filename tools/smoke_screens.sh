#!/usr/bin/env bash
# Opens screens on an emulator and fails with the stack trace if the app crashes.
set -uo pipefail
PKG=com.darknet.tool
APK=app/build/outputs/apk/full/debug/app-full-debug.apk
adb root && adb wait-for-device
adb install -g "$APK" || exit 1
failed=0
for screen in feature.files.MainSettingsActivity io.github.abdurazaaqmohammed.terminal; do
  case "$screen" in
    *terminal) name=io.github.abdurazaaqmohammed.terminal.TerminalActivity ;;
    *) name=io.github.abdurazaaqmohammed.$screen ;;
  esac
  adb shell am force-stop $PKG
  adb logcat -c
  adb shell am start -W -n "$PKG/$name"
  sleep 15
  adb logcat -d -s AndroidRuntime:E > crash.txt
  if grep -q "FATAL EXCEPTION" crash.txt; then
    echo "::error::$name crashed"
    cat crash.txt
    failed=1
  else
    echo "$name opened without a crash"
    adb shell dumpsys activity activities | grep -m3 ResumedActivity
  fi
done
exit $failed
