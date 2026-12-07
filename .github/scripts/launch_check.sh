#!/usr/bin/env bash
# Installs the release build, opens it and prints any crash.
set -u
PKG=com.gooseco.gotchbible
adb install -r new.apk
adb logcat -c
adb shell am start -W -n "$PKG/.MainActivity" || true
sleep 20
adb logcat -d -b crash | tee crash.txt
if adb shell pidof "$PKG" >/dev/null; then echo "RESULT: running"; else echo "RESULT: NOT RUNNING"; fi
