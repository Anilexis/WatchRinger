# WATCH (WatchRinger)

Утилита управления штатным режимом звонка Samsung Galaxy S23 Ultra (One UI 9, Android 17 / API 37) по состоянию ношения и HFP-доступности OnePlus Watch 4 (Android 16 / API 36).

- Техническое задание: `/home/dev/projects/WATCH/app.md`
- Правила и инварианты проекта: `/home/dev/projects/WATCH/AGENTS.md`

## Структура проекта

- `/home/dev/projects/WATCH/android/` — изолированный Kotlin/Gradle-проект:
  - `:core` — общий протокол, состояния ношения, автомат решений и unit-тесты (JVM).
  - `:phone` — Android-приложение для телефона (`applicationId = com.watchringer.app`, `minSdk = 34`, `targetSdk = 37`, поддержка списка из нескольких доверенных часов Wear OS).
  - `:wear` — Wear OS приложение для часов (`applicationId = com.watchringer.app`, `minSdk = 30`, `targetSdk = 36` — совместимо с Wear OS 3.5 / 4 на TicWatch Pro 5 и Wear OS 6 на OnePlus Watch 4).
- `/home/dev/projects/WATCH/docs/` — материалы диагностики (`support.md`) и протоколы испытаний.
- `/home/dev/projects/WATCH/scripts/` — скрипты проверки окружения и собранных APK.

## Окружение

- OpenJDK 27 (`/opt/jdk-27.0.1.0.2+1`, bytecode target JVM 21)
- Android SDK (`/opt/android-sdk`): `platforms/android-36`, `platforms/android-37.2`, `build-tools/37.0.0`, `platform-tools`
- Gradle Wrapper 9.8.2, AGP 9.5.0, Kotlin 2.4.21
- `ktlint` 1.8.0 (`/usr/local/bin/ktlint`)

## Основные команды

```bash
# Проверка окружения
/home/dev/projects/WATCH/scripts/verify-env.sh

# Unit-тесты логики (:core)
cd /home/dev/projects/WATCH/android && ./gradlew :core:test

# Сборка debug APK для телефона и часов
cd /home/dev/projects/WATCH/android && ./gradlew :phone:assembleDebug :wear:assembleDebug

# Android Lint
cd /home/dev/projects/WATCH/android && ./gradlew :phone:lintDebug :wear:lintDebug

# Проверка стиля Kotlin
cd /home/dev/projects/WATCH && ktlint "android/*/src/**/*.kt"

# Проверка совпадения applicationId, подписи и SHA-256 APK
/home/dev/projects/WATCH/scripts/apk-info.sh
```

## Внешняя подпись release-сборок

Ключи подписи и пароли никогда не хранятся в репозитории. Для release-сборки обоих модулей с единой подписью задайте переменные окружения:
- `WATCHRINGER_KEYSTORE_PATH`
- `WATCHRINGER_KEYSTORE_PASSWORD`
- `WATCHRINGER_KEY_ALIAS`
- `WATCHRINGER_KEY_PASSWORD`

Либо укажите путь к внешнему `.properties`-файлу через `WATCHRINGER_SIGNING_PROPS` (с ключами `storeFile`, `storePassword`, `keyAlias`, `keyPassword`).
