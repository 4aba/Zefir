#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Checks the promises of the README on finished APKs: only the expected permissions, voice typing inside, 16 KB pages.
set -euo pipefail
tools="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)"
allowed="READ_USER_DICTIONARY RECEIVE_BOOT_COMPLETED RECORD_AUDIO READ_MEDIA_IMAGES READ_MEDIA_VISUAL_USER_SELECTED READ_EXTERNAL_STORAGE VIBRATE WRITE_USER_DICTIONARY DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"

for apk in "$1"/*.apk; do
    echo "== $apk"
    for permission in $("$tools/aapt2" dump permissions "$apk" | grep -o "name='[^']*'" | cut -d"'" -f2); do
        [[ " $allowed " == *" ${permission##*.} "* ]] || { echo "Unexpected permission: $permission"; exit 1; }
    done
    list="$(unzip -v "$apk")"
    for asset in en-ru-uk.tzf silero_vad.onnx; do
        grep "assets/voice/$asset" <<<"$list" | grep -q Stored || { echo "$asset is missing or compressed"; exit 1; }
    done
    for language in en-US ru uk; do
        grep -q "assets/dicts/main_$language.dict" <<<"$list" || { echo "No dictionary for $language"; exit 1; }
    done
    for library in $(grep -o 'lib/[^/]*/' <<<"$list" | sort -u); do
        echo "$library"
        grep -q "${library}libzefir_voice.so" <<<"$list" || { echo "No voice library in $library"; exit 1; }
        grep -q "${library}libjni_latinime.so" <<<"$list" || { echo "No dictionary library in $library"; exit 1; }
    done
    "$tools/zipalign" -c -P 16 4 "$apk"
    if [ -n "${ZEFIR_KEYSTORE:-}" ]; then "$tools/apksigner" verify --print-certs "$apk" | grep SHA-256; fi
done
