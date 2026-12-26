#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Installs the test build on the connected device or emulator and runs src/androidTest there.
# Before: ./gradlew assembleDebugNoMinify assembleDebugNoMinifyAndroidTest -Pdevice -Pabi=x86_64
set -uo pipefail
out=device-tests
mkdir -p "$out"
adb install -r -g "$(ls app/build/outputs/apk/debugNoMinify/*universal*.apk | head -1)"
adb install -r "$(ls app/build/outputs/apk/androidTest/debugNoMinify/*.apk | head -1)"
adb logcat -c
adb shell am instrument -w io.github.dezfix.openklava.debug.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/result.txt"
adb logcat -d > "$out/logcat.txt"
adb pull /data/local/tmp/screenshots "$out/" || true
grep -E "OpenKlavaTest|GlideTyping" "$out/logcat.txt" || true
# am instrument always reports success
grep -q "^OK (" "$out/result.txt"
