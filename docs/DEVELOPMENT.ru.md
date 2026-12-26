# Разработка

[English](DEVELOPMENT.md) · **Русский**

## Сборка

Нужны JDK 17, Android SDK с NDK 28 и [Rust](https://rustup.rs). `scripts/prepare-voice.sh` скачивает TinyASR с заданным коммитом, собирает её и распаковывает модели. Без этого приложение тоже соберётся, но без клавиши микрофона.

```bash
scripts/prepare-voice.sh models arm64-v8a
./gradlew assembleDebug -Pabi=arm64-v8a
```

Отладочная сборка ставится рядом с обычной.

## Тесты

| Что | Команда |
|---|---|
| Логика, на компьютере, нужен JDK 21 | `./gradlew testRunTestsUnitTest` |
| Настоящая клавиатура: набор, росчерк, голос, скриншоты | `./gradlew assembleDebugNoMinify assembleDebugNoMinifyAndroidTest -Pdevice -Pabi=x86_64`, затем `scripts/test-on-device.sh` |
| Разрешения и содержимое APK | `scripts/check-apk.sh app/build/outputs/apk/release` |

GitHub Actions запускает всё это при каждой отправке кода. Результаты и скриншоты эмулятора лежат в артефакте `device-tests`.

## Иконка

`python tools/make-icon.py` рисует логотип и все иконки приложения.

## Выпуск версии

1. Поднимите `versionCode` и `versionName` в `app/build.gradle.kts`.
2. Опишите версию в `CHANGELOG.md` и `CHANGELOG.ru.md`.
3. Отправьте в `main` и дождитесь зелёных проверок.
4. Отправьте тег, остальное сделает GitHub Actions:

```bash
git tag v1.0.0
git push origin v1.0.0
```

Ключ, которым подписаны релизы, лежит в секретах репозитория `OPENKLAVA_KEYSTORE` и `OPENKLAVA_KEYSTORE_PASSWORD`. Если его потерять, установленные копии нельзя будет обновить, поэтому владелец хранит резервную копию.
