# Development

**English** · [Русский](DEVELOPMENT.ru.md)

## Build

You need JDK 17, the Android SDK with NDK 28 and [Rust](https://rustup.rs). `scripts/prepare-voice.sh` downloads TinyASR at a fixed commit, builds it and unpacks the models. Without it the app builds too, but has no microphone key.

```bash
scripts/prepare-voice.sh models arm64-v8a
./gradlew assembleDebug -Pabi=arm64-v8a
```

The debug build is installed next to the release one.

## Tests

| What | Command |
|---|---|
| Logic, on the computer, needs JDK 21 | `./gradlew testRunTestsUnitTest` |
| Real keyboard: typing, glide, voice, screenshots | `./gradlew assembleDebugNoMinify assembleDebugNoMinifyAndroidTest -Pdevice -Pabi=x86_64`, then `scripts/test-on-device.sh` |
| Permissions and contents of the APK | `scripts/check-apk.sh app/build/outputs/apk/release` |

GitHub Actions runs all of them on every push. Results and screenshots of the emulator are in the `device-tests` artifact.

## Icon

`python tools/make-icon.py` draws the logo and all launcher icons.

## Releasing

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Describe the version in `CHANGELOG.md` and `CHANGELOG.ru.md`.
3. Push to `main` and wait for green checks.
4. Push the tag, the rest is done by GitHub Actions:

```bash
git tag v1.0.0
git push origin v1.0.0
```

The key that signs releases is in the repository secrets `OPENKLAVA_KEYSTORE` and `OPENKLAVA_KEYSTORE_PASSWORD`. If it is lost, installed copies can no longer be updated, so its owner keeps a backup.
