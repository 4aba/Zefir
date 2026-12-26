#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Installs the test build on the connected device or emulator and runs src/androidTest there.
# Before: ./gradlew assembleDebugNoMinify assembleDebugNoMinifyAndroidTest -Pdevice -Pabi=x86_64
set -uo pipefail
out=device-tests
mkdir -p "$out"
# "Pixel Launcher isn't responding" and the like must not cover the keyboard
adb shell settings put global hide_error_dialogs 1
adb install -r -g "$(ls app/build/outputs/apk/debugNoMinify/*universal*.apk | head -1)"
adb install -r "$(ls app/build/outputs/apk/androidTest/debugNoMinify/*.apk | head -1)"
# The keyboard restarts itself after the message that the phone has started, so let it arrive before the tests.
adb shell ime enable io.github.dezfix.zefir.debug/helium314.keyboard.latin.LatinIME
adb shell ime set io.github.dezfix.zefir.debug/helium314.keyboard.latin.LatinIME
adb shell timeout 90 am wait-for-broadcast-idle || true
# the dialog can already be there after a slow start of the emulator
adb shell am force-stop com.google.android.apps.nexuslauncher
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
adb logcat -c
adb shell am instrument -w io.github.dezfix.zefir.debug.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/result.txt"
adb logcat -d > "$out/logcat.txt"
adb pull /data/local/tmp/screenshots "$out/" || true
grep -E "ZefirTest|GlideTyping" "$out/logcat.txt" || true
# am instrument always reports success
grep -q "^OK (" "$out/result.txt"
