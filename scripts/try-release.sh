#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Starts the release APK on an emulator (1080 x 2400), types, glides and presses the microphone key.
# The release build is shrunk, so it can break where the test build works. Usage: scripts/try-release.sh <apk>
set -uo pipefail
app=io.github.dezfix.zefir
ime=$app/helium314.keyboard.latin.LatinIME
out=release-try
mkdir -p "$out"
apk="$1"
tools="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)"
if ! "$tools/apksigner" verify "$apk" >/dev/null 2>&1; then
    # builds of ordinary commits are not signed
    keytool -genkeypair -keystore "$out/try.jks" -storepass password -alias try -keyalg RSA -validity 10 -dname CN=try
    "$tools/apksigner" sign --ks "$out/try.jks" --ks-pass pass:password --out "$out/signed.apk" "$apk"
    apk="$out/signed.apk"
fi
# "Pixel Launcher isn't responding" and the like must not cover the keyboard
adb shell settings put global hide_error_dialogs 1
adb shell timeout 60 am wait-for-broadcast-idle || true
# the dialog can already be there after a slow start of the emulator
adb shell am force-stop com.google.android.apps.nexuslauncher
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
adb install -r -g "$apk" || exit 1
shot() { sleep 2; adb exec-out screencap -p > "$out/$1.png"; }
tap() { adb shell input tap "$1" "$2"; }

adb logcat -c
# the welcome screen is shown until the keyboard is chosen
adb shell am start -W -n $app/helium314.keyboard.settings.SettingsActivity
shot welcome
adb shell am force-stop $app
# the message about it makes the system go back to its own keyboard, so let it arrive first
adb shell timeout 30 am wait-for-broadcast-idle >/dev/null || true
# the system needs a moment to notice a new keyboard
for _ in $(seq 20); do
    adb shell ime enable $ime
    adb shell ime set $ime
    sleep 2
    [ "$(adb shell settings get secure default_input_method | tr -d '\r')" = $ime ] && break
done

adb shell am start -W -n $app/helium314.keyboard.settings.SettingsActivity
sleep 4
shot settings
tap 984 212 # search field
sleep 4
tap 594 2174; tap 594 2174 # space, to see that the keyboard is alive
sleep 8 # reading of the dictionary
adb shell "input motionevent DOWN 702 1852; input motionevent MOVE 486 1770; input motionevent MOVE 270 1690; input motionevent MOVE 600 1770; input motionevent MOVE 972 1852; input motionevent MOVE 918 1690; input motionevent UP 918 1690"
shot glide
tap 1016 1555 # microphone
sleep 6
shot voice
adb logcat -d > "$out/logcat.txt"
rm -f "$out/signed.apk" "$out/try.jks"
grep -E "GlideTyping|Voice" "$out/logcat.txt"
if grep -E "FATAL EXCEPTION|Fatal signal|UnsatisfiedLinkError|NoSuchMethodError|ClassNotFoundException.*helium314" "$out/logcat.txt"; then exit 1; fi
adb shell pidof $app || { echo "The keyboard is not running"; exit 1; }
words="$(grep -oE "GlideTyping: en_US: [0-9]+" "$out/logcat.txt" | grep -oE "[0-9]+$" | sort -n | tail -1)"
[ "${words:-0}" -gt 100000 ] || { echo "Glide typing has only ${words:-0} words"; exit 1; }
