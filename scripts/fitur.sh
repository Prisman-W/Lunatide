#!/usr/bin/env bash
# Jalankan tes fitur (UiAutomator) di emulator. Hasil dan log disimpan; keluar dengan kode tes.
set -u
adb uninstall com.lunatide.app >/dev/null 2>&1 || true   # buang APK release agar tanda tangan debug tidak bentrok
adb logcat -c
./gradlew --no-daemon connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.lunatide.app.FiturTest
code=$?
adb logcat -d > logcat-fitur.txt
echo "=== FiturTest ==="
grep -E "FiturTest|FATAL EXCEPTION" logcat-fitur.txt | grep -E "LOLOS|GAGAL|FATAL" | cut -c1-600 | head -60
grep -B2 -A25 "FATAL EXCEPTION" logcat-fitur.txt | head -80
exit $code
