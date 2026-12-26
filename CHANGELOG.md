# Changelog

**English** · [Русский](CHANGELOG.ru.md)

The format is [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), versions follow [SemVer](https://semver.org/).

## [1.0.0] - 2026-12-26

The first version, based on HeliBoard 4.2.

### Added
- **Voice typing without the internet.** TinyASR writes in the language of the current layout. English, Russian and Ukrainian are built in, models for other languages are added from a file.
- **Open glide typing.** Works without a closed library.
- **Ukrainian dictionary**, and an English layout next to a non-Latin system language.
- **Ukrainian letters on the Russian layout** with a long press: і, ї, є, ґ.

### Changed
- **New look.** Flat round keys, pill-shaped space bar and function keys, colors of the wallpaper on Android 12 and newer, the microphone on the suggestion strip.
- **Backups are off.** Android does not copy the data of the keyboard to the cloud.

### Fixed
- Opening the settings of a fresh install no longer deletes the dictionary the keyboard is using.

### Removed
- Reading contacts, collecting glide data and loading native libraries from files.
