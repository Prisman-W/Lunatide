#!/usr/bin/env bash
# Uji asap di emulator: pasang APK, buka, pastikan tidak crash. Log disimpan ke logcat.txt.
set -u
APK="${1:-Lunatide.apk}"
PKG=com.lunatide.app
adb install -r "$APK" || { echo "::error::Gagal memasang APK"; exit 1; }
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
sleep 20
adb logcat -d > logcat.txt
echo "=== crash buffer ==="
adb logcat -d -b crash | tail -80
echo "=== AndroidRuntime ==="
grep -E "FATAL EXCEPTION|AndroidRuntime|Caused by" logcat.txt | head -40
if ! adb shell pidof $PKG >/dev/null || grep -q "FATAL EXCEPTION" logcat.txt; then
  echo "::error::Aplikasi crash atau berhenti saat dibuka"
  exit 1
fi
echo "Aplikasi tetap hidup setelah 20 detik."
