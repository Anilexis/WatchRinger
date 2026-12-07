# WatchRinger (WATCH)

**Language:** [English](#english) · [Русский](#русский)

---

<a id="english"></a>

## English

### Problem This App Solves

> **Bug:** After updating Galaxy S23 Ultra (`SM-S918B`, One UI 9 / Android 17, build `S918BXXUAGZIF`) to One UI 9, enabling OHealth's **"Mute incoming-call ringtone on phone while wearing watch"** silences **BOTH** the phone and OnePlus Watch 4 (`OPWWE261`, build `OPWWE261_11_A.128`, OHealth `5.1.16_6754b7e_261203`).
>
> **Repro (native tools only, DND off):**
> 1. Pair watch via OHealth with Bluetooth calling enabled; phone in Sound mode.
> 2. Enable OHealth's incoming-call ringtone muting.
> 3. Wear watch and receive a cellular call -> Phone is silent, watch gives **NO** vibration or call alert.
>
> **ADB findings:**
> - With OHealth muting ON: suppressed effects `0->3`, Samsung Telecom logs `isVolumeOverZero=true`, `shouldRingForContact=false`, `SKIP_RINGING`; watch HFP logs show no `CALLSETUP`/`RING_INDICATION`.
> - Control: Removing watch OR disabling OHealth call muting (using native Galaxy Mute) restores normal call alerts (`shouldRingForContact=true`, watch vibrates).

### How WatchRinger Works

WatchRinger replaces OHealth's broken call-muting toggle with a clean, event-driven, public-API workaround:

1. **Watch off-body sensor (`:wear`)**: Listens strictly by events to `Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT` (`34`) — immediate `OFF_WRIST`, 1 s stabilization for `WORN`, 5 s startup timeout (`UNKNOWN`), zero heart-rate/accelerometer polling, no permanent wake lock. The watch app never vibrates or intercepts calls itself — native Wear OS handles incoming call alerts.
2. **Freshness & binding (`:core` + Wear OS Data Layer)**: Phone and watch share the same `applicationId` (`com.watchringer.app`) and compatible signing. Users explicitly bind trusted watches via a 6-digit visual confirmation code and separately select each watch's Bluetooth HFP device (`BluetoothProfile.HEADSET`). Freshness is enforced by phone-initiated nonce challenges checked strictly on the phone's monotonic clock (`8 s` refresh, `20 s` expiry).
3. **Serialized audio controller & atomic ownership journal (`:phone`)**: When a trusted watch is confirmed `WORN` and its HFP profile is connected (and the phone is in `Sound` mode with DND off), the phone switches to native `AudioManager.RINGER_MODE_SILENT`. Taking the watch off, losing HFP, freshness expiry, or tapping **"Stop & restore sound"** immediately restores the original profile. Manual user ringer/DND changes yield control immediately.

### Supported Devices & Multi-Watch Support

- **Phone (`:phone`)**: `minSdk = 34`, `targetSdk = 37` (designed for Samsung Galaxy S23 Ultra `SM-S918B`, One UI 9 / Android 17).
- **Watch (`:wear`)**: `minSdk = 30`, `targetSdk = 36` — compatible with **OnePlus Watch 4** (Wear OS 6 / API 36) as well as **TicWatch Pro 5** (Wear OS 3.5 / 4) and other Wear OS 3.0–6 watches.
- **Multiple trusted watches**: You can bind multiple watches (e.g., OnePlus Watch 4 and TicWatch Pro 5) in one list without re-pairing; whichever trusted watch is currently worn and HFP-connected becomes active. The OHealth ringtone-mute confirmation applies only to OnePlus watches.

### Privacy & Minimal Permissions

- Standard public Android APIs only — no root, Shizuku, hidden APIs, or ADB runtime dependency.
- **Zero forbidden permissions**: no `INTERNET`, `WAKE_LOCK`, call log, contacts, microphone, location, notification content/listener, Accessibility, or Dialer/CallScreening roles.
- Local diagnostic logs are sanitized (no phone numbers, owner names, MAC addresses, serials, or health data) with preview before manual export.

### Project Structure

- `android/:core` — pure Kotlin/JVM protocol, sensor filter, atomic journal recovery logic, serialized automation engine, and JUnit tests.
- `android/:phone` — Samsung One UI 9 / Material 3 Expressive phone app (`com.watchringer.app`).
- `android/:wear` — Wear OS Material 3 Expressive companion sensor app (`com.watchringer.app`).
- `docs/DESIGN.md` — architecture, Mermaid diagrams, protocol spec, UI/UX system, and OS limitations.
- `scripts/verify-env.sh` & `scripts/apk-info.sh` — environment check and APK `applicationId` / signing / SHA-256 verification.

### Build, Test & Verify

```bash
# Check local toolchain
./scripts/verify-env.sh

# Run JVM unit tests (:core)
cd android && ./gradlew :core:test

# Build debug APKs for phone and watch
cd android && ./gradlew :phone:assembleDebug :wear:assembleDebug

# Run Android Lint
cd android && ./gradlew :phone:lintDebug :wear:lintDebug

# Check Kotlin code style
ktlint "android/*/src/**/*.kt"

# Verify matching applicationId, signing cert, and SHA-256 of both APKs
./scripts/apk-info.sh
```

### Installing on Phone & Watch (Sideload)

1. Install `android/phone/build/outputs/apk/debug/phone-debug.apk` on the phone (via file manager or `adb install -r`).
2. Install `android/wear/build/outputs/apk/debug/wear-debug.apk` on the watch via **Wireless ADB** (`adb pair` -> `adb connect` -> `adb install -r`) or a phone-side ADB installer such as **Wear Installer 2** / **Bugjaeger**.
3. For release builds with your own external keystore (never committed to git), set `WATCHRINGER_SIGNING_PROPS` or `WATCHRINGER_KEYSTORE_PATH`, `WATCHRINGER_KEYSTORE_PASSWORD`, `WATCHRINGER_KEY_ALIAS`, `WATCHRINGER_KEY_PASSWORD`.

> **Verification note:** Unit tests (`:core:test`), debug APK builds, Android Lint, `ktlint`, and APK signature/permission audits pass automatically. Real-device validation (sensor 34 delivery with screen off, HFP state, native `RINGER_MODE_SILENT` call vibration, Doze latency, and battery impact) must be performed on physical devices.

---

<a id="русский"></a>

## Русский

### Какую проблему решает приложение

> **Баг:** После обновления Samsung Galaxy S23 Ultra (`SM-S918B`, One UI 9 / Android 17, сборка `S918BXXUAGZIF`) до One UI 9 включение опции OHealth **«Отключить рингтон входящих вызовов на телефоне, когда часы надеты»** заглушает **И телефон, И часы** OnePlus Watch 4 (`OPWWE261`, сборка `OPWWE261_11_A.128`, OHealth `5.1.16_6754b7e_261203`).
>
> **Воспроизведение (только штатные средства, DND выключен):**
> 1. Часы сопряжены через OHealth, звонки по Bluetooth включены, телефон в режиме «Звук».
> 2. В OHealth включено отключение рингтона входящих вызовов на телефоне.
> 3. Часы надеты, поступает сотовый вызов -> телефон молчит, на часах **НЕТ** вибрации и оповещения о звонке.
>
> **Данные ADB:**
> - При включённом приглушении OHealth: `suppressed effects 0->3`, Samsung Telecom пишет `isVolumeOverZero=true`, `shouldRingForContact=false`, `SKIP_RINGING`; в HFP-журнале часов нет `CALLSETUP`/`RING_INDICATION`.
> - Контроль: снятие часов ИЛИ выключение опции OHealth (со штатным режимом «Без звука» на Galaxy) восстанавливает нормальную работу (`shouldRingForContact=true`, часы вибрируют).

### Как работает WatchRinger

1. **Датчик ношения на часах (`:wear`)**: событийное чтение `Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT` (`34`) — немедленный `OFF_WRIST`, стабилизация `WORN` 1 с, таймаут старта 5 с (`UNKNOWN`), без опроса пульса/акселерометра и без постоянного wake lock. Утилита сама не вибрирует и не перехватывает звонки — оповещение делает штатный обработчик Wear OS.
2. **Свежесть и привязка (`:core` + Wear OS Data Layer)**: оба модуля имеют одинаковый `applicationId` (`com.watchringer.app`) и совместимую подпись. Пользователь явно добавляет доверенные часы по 6-значному коду подтверждения и выбирает для каждых часов Bluetooth HFP-устройство (`BluetoothProfile.HEADSET`). Свежесть подтверждается запросами телефона с одноразовым nonce по монотонным часам телефона (`8 с` обновление, `20 с` истечение).
3. **Сериализованный контроллер звука и атомарный журнал владения (`:phone`)**: при подтверждённом `WORN` и активном HFP телефон переводится в штатный `AudioManager.RINGER_MODE_SILENT` (без изменения DND). При снятии часов, потере HFP, истечении свежести или нажатии **«Остановить и вернуть звук»** исходный профиль возвращается. Ручная смена профиля/DND пользователем немедленно уступает управление.

### Поддерживаемые устройства и мульти-часы

- **Телефон (`:phone`)**: `minSdk = 34`, `targetSdk = 37` (целевой аппарат — Samsung Galaxy S23 Ultra `SM-S918B`, One UI 9 / Android 17).
- **Часы (`:wear`)**: `minSdk = 30`, `targetSdk = 36` — совместимо с **OnePlus Watch 4** (Wear OS 6 / API 36), **TicWatch Pro 5** (Wear OS 3.5 / 4) и другими часами Wear OS 3.0–6.
- **Несколько доверенных часов**: можно добавить несколько часов в один список (например, OnePlus Watch 4 и TicWatch Pro 5) без ручной перепривязки; активными становятся те, которые сейчас надеты и подключены по HFP. Проверка настройки OHealth требуется только для часов OnePlus.

### Приватность и минимальные разрешения

- Только публичные API Android — без root, Shizuku, скрытых API и зависимости от ADB в работе.
- **Нет запрещённых разрешений**: отсутствуют `INTERNET`, `WAKE_LOCK`, журнал звонков, контакты, микрофон, геолокация, чтение уведомлений, Accessibility и роли Dialer/CallScreening.
- Локальный журнал обезличен (без номеров, имён, MAC-адресов, серийников и данных здоровья) и поддерживает предпросмотр перед ручным экспортом.

### Структура и сборка

- `android/:core` — чистый Kotlin/JVM-модуль (протокол, фильтр датчика, восстановление журнала, автомат решений и unit-тесты).
- `android/:phone` — приложение для телефона в стиле One UI 9 / Material 3 Expressive (`com.watchringer.app`).
- `android/:wear` — приложение для часов на Wear OS Material 3 Expressive (`com.watchringer.app`).
- `docs/DESIGN.md` — подробный дизайн-документ с диаграммами архитектуры и UI/UX.
- `app.md` — исходное ТЗ, `AGENTS.md` — правила разработки.

```bash
# Проверка окружения
./scripts/verify-env.sh

# Unit-тесты (:core)
cd android && ./gradlew :core:test

# Сборка debug APK для телефона и часов
cd android && ./gradlew :phone:assembleDebug :wear:assembleDebug

# Android Lint и стиль Kotlin
cd android && ./gradlew :phone:lintDebug :wear:lintDebug
ktlint "android/*/src/**/*.kt"

# Проверка совпадения applicationId, подписи и SHA-256 APK
./scripts/apk-info.sh
```

### Установка и внешняя подпись

- Телефон: установите `android/phone/build/outputs/apk/debug/phone-debug.apk` через файловый менеджер или `adb install -r`.
- Часы: установите `android/wear/build/outputs/apk/debug/wear-debug.apk` через **Отладку по Wi-Fi (Wireless ADB)** с ПК (`adb pair` -> `adb connect` -> `adb install -r`) либо с телефона через **Wear Installer 2** / **Bugjaeger**.
- Release-подпись хранится строго вне репозитория: задайте `WATCHRINGER_SIGNING_PROPS` или переменные `WATCHRINGER_KEYSTORE_PATH`, `WATCHRINGER_KEYSTORE_PASSWORD`, `WATCHRINGER_KEY_ALIAS`, `WATCHRINGER_KEY_PASSWORD`.

> **Статус проверок:** unit-тесты (`:core:test`), сборка обоих APK, Android Lint, `ktlint` и аудит подписи/разрешений пройдены автоматически. Испытания на реальных устройствах (доставка датчика `34` при выключенном экране, HFP, контрольные звонки, Doze и расход батареи) проводятся отдельно на физической паре устройств.
