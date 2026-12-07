# Дизайн-документ WATCH (WatchRinger)

Архитектура, протокол и UI/UX-система утилиты управления штатным режимом звонка Samsung Galaxy S23 Ultra (One UI 9, Android 17 / API 37) по состоянию ношения и HFP-доступности OnePlus Watch 4 (Android 16 / API 36).

- Исходное ТЗ: `/home/dev/projects/WATCH/app.md`
- Правила и инварианты: `/home/dev/projects/WATCH/AGENTS.md`

---

## 1. Контекст и инженерная цель

После обновления Samsung Galaxy S23 Ultra (`SM-S918B`, `S918BXXUAGZIF`) до **One UI 9** опция OHealth (`com.heytap.health.international` `5.1.16_6754b7e_261203`) «Отключить рингтон входящих вызовов на телефоне» приводит к `shouldRingForContact=false` и отсутствию HFP-вибрации на часах OnePlus Watch 4 (`OPWWE261`, `OPWWE261_11_A.128`). При выключенной опции OHealth и штатном режиме телефона `AudioManager.RINGER_MODE_SILENT` телефон молчит, а часы получают `EVENT_TYPE_CURRENT_CALLS` и вибрируют штатными средствами Wear OS.

Задача **WatchRinger**:
- при надетых выбранных OnePlus Watch 4 и подтверждённой доступности HFP (`BluetoothProfile.HEADSET`) переводить телефон из «Звука» в штатный `RINGER_MODE_SILENT`;
- при снятии часов (`OFF_WRIST`), потере HFP, истечении свежести, ручном изменении режима пользователем или нажатии «Остановить и вернуть звук» немедленно возвращать исходный профиль (или уступать управление пользователю);
- **не** изменять пользовательский DND, не вызывать `requestListenerHints()`, не менять настройки OHealth, каналы уведомлений, медиа/будильники и не обрабатывать звонки на часах.

---

## 2. Системная архитектура

Проект изолирован в `/home/dev/projects/WATCH/android` и разделён на три модуля с жёсткими границами ответственности:

```mermaid
flowchart LR
    subgraph Wear["Модуль :wear (OnePlus Watch 4, API 36)"]
        S34["Sensor 34 (LOW_LATENCY_OFFBODY_DETECT)"]
        WSF["WatchSensorFilter (:core)"]
        WMON["OffBodySensorMonitor"]
        WLS["WatchWearListenerService"]
        WUI["WatchMainScreen (Wear M3)"]
        S34 --> WMON --> WSF --> WMON
        WMON --> WUI
        WLS <--> WMON
    end

    subgraph Phone["Модуль :phone (Galaxy S23 Ultra, API 37)"]
        PLS["PhoneWearListenerService"]
        WDL["WearDataLayerClient"]
        HFP["HfpMonitor (HEADSET proxy)"]
        AUD["PhoneAudioController (AudioManager)"]
        JRN["AtomicOwnershipJournalStore"]
        ENG["PhoneAutomationEngine (:core)"]
        CRD["PhoneRuntimeCoordinator (serialized)"]
        FGS["WatchRingerForegroundService"]
        PUI["One UI 9 Compose UI (4 вкладки)"]
        PLS --> CRD
        WDL <--> CRD
        HFP --> CRD
        CRD <--> ENG
        CRD --> AUD
        CRD --> JRN
        CRD <--> FGS
        CRD --> PUI
    end

    WMON <-->|Wear OS Data Layer MessageClient| WDL
    WLS <-->|Challenge / Pair Ack| PLS
```

### Принципы разделения
- **`:core` (чистый Kotlin/JVM)** не зависит от Android SDK: содержит протокол, `WatchSensorFilter`, контракт журнала владения и `evaluateStartupRecovery`, `DiagnosticLogBuffer` и детерминированный `PhoneAutomationEngine`. Это позволяет прогонять полную матрицу отказов и гонок за миллисекунды в JVM unit-тестах.
- **`:phone`** оборачивает `PhoneAutomationEngine` в один сериализованный `PhoneRuntimeCoordinator` (единый последовательный обработчик команд, не привязанный к жизненному циклу Activity).
- **`:wear`** работает строго по событиям датчика `34`, без опроса пульса/акселерометра и без постоянного wake lock; сама утилита не вибрирует и не перехватывает звонки.

---

## 3. Протокол, свежесть и привязка часов

Оба модуля имеют одинаковый `applicationId` (`com.watchringer.app`) и совместимую подпись. Обмен идёт через Wear OS Data Layer (`MessageClient` + `WearableListenerService` + capabilities `watch_ringer_sensor_v1` и `watch_ringer_controller_v1`).

### 3.1. Сообщения протокола v1
Детерминированный компактный UTF-8 формат `key=value` (`ProtocolCodec`):
- `/watchringer/v1/wear_event` — `v`, `sessionId`, `seq` (монотонный), `state` (`WORN` / `OFF_WRIST` / `UNKNOWN`), `sensorAvailable`.
- `/watchringer/v1/challenge_req` — `v`, `nonce` (одноразовый идентификатор телефона), `expectedSessionId`.
- `/watchringer/v1/challenge_resp` — `v`, `nonce`, `sessionId`, `seq`, `state`, `sensorAvailable`.
- `/watchringer/v1/pair_req` / `/watchringer/v1/pair_ack` — `v`, `code` (6-значный визуальный код), `nonce`, `accepted`, `sessionId`.

### 3.2. Свежесть по монотонным часам телефона

```mermaid
sequenceDiagram
    participant W as OnePlus Watch 4 (:wear)
    participant P as Galaxy S23 Ultra (:phone)
    Note over P: Монотонные часы SystemClock.elapsedRealtime()
    W->>P: wear_event(sessionId=S1, seq=1, state=WORN)
    P->>W: challenge_req(nonce=N1)
    W->>P: challenge_resp(nonce=N1, sessionId=S1, seq=1, state=WORN)
    Note over P: Ответ в пределах 4с -> WORN подтверждён (t0)
    Note over P: Проверка HFP=OK, DND=OFF, Ringer=NORMAL -> SILENT
    loop Каждые 8с пока активно приглушение
        P->>W: challenge_req(nonce=Nk)
        W->>P: challenge_resp(nonce=Nk, sessionId=S1, seq=k, state=WORN)
    end
    alt Снятие часов (0.0f) или потеря HFP или t - t_last >= 20с
        W-->>P: wear_event(state=OFF_WRIST) (немедленно)
        Note over P: Немедленный возврат исходного профиля + очистка журнала
    end
```

- Время часов **никогда** не сравнивается с `elapsedRealtime` телефона.
- Просроченный, повторный (`seq <= lastSeq`), пришедший из старого `sessionId` или от невыбранного узла (`sourceNodeId != boundNodeId`) сигнал `WORN` отвергается.
- Облачная достижимость узла (`!node.isNearby`) помечается предупреждением и никогда не считается доказательством готовности HFP.
- Пользователь явно добавляет доверенные часы Wear OS (поддерживается список из нескольких часов, например OnePlus Watch 4 и TicWatch Pro 5): подтверждение 6-значным кодом Data Layer + явный выбор HFP-устройства (`BluetoothProfile.HEADSET`) для каждых часов. Модуль `:wear` собран с `minSdk = 30` (API 30–36, с безопасным ветвлением `POST_NOTIFICATIONS` на API 33+ и `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` на API 34+). Непривязанные часы и гарнитуры не дают права на приглушение; при одновременном подключении второго HFP-устройства по умолчанию активна защитная пауза. Проверка OHealth запрашивается только для профилей часов OnePlus.

---

## 4. Сериализованный контроллер звука и атомарный журнал владения

```mermaid
stateDiagram-v2
    [*] --> Idle: mode=OFF / OBSERVATION
    Idle --> PendingMute: ACTIVE + WORN(fresh) + HFP + NORMAL + !DND
    PendingMute --> ConfirmedMute: setRingerMode(SILENT) + readback OK
    PendingMute --> Restoring: readback/DND side effect error
    ConfirmedMute --> PendingRestore: OFF_WRIST / UNKNOWN / HFP lost / 20s expiry / Stop
    ConfirmedMute --> ManualYield: external ringer or DND change
    PendingRestore --> Idle: restore OK + clear journal
    Restoring --> Idle: restore attempted + alert
    ManualYield --> Idle: clear journal (no re-mute in same wear session)
```

- **Атомарная запись журнала (`AtomicOwnershipJournalStore`)**: запись во временный файл -> `FileDescriptor.sync()` -> атомарный `renameTo`.
- **Восстановление после сбоя / перезагрузки (`evaluateStartupRecovery`)**:
  - `PENDING_MUTE` + фактический режим уже `SILENT` (и DND не включён) -> вернуть `originalProfile` и очистить журнал;
  - `PENDING_MUTE` + фактический режим всё ещё `originalProfile` -> просто очистить журнал без изменения громкости;
  - `CONFIRMED_MUTE` / `PENDING_RESTORE` + фактический режим `SILENT` -> вернуть `originalProfile` (+ `originalRingVolume`, если именно приглушение его изменило); если пользователь уже сменил режим вручную -> уступить и очистить журнал.
- **Команда «Остановить и вернуть звук»** (в UI и в уведомлении FGS): сначала `stopInProgress = true` (блокирует параллельный `WORN`), затем возврат и проверка профиля чтением, и только после подтверждения — остановка Foreground Service.

---

## 5. Дизайн-система и UI/UX (стиль `SubFilterAndroid` — One UI 9 + Material 3 Expressive)

Интерфейс выполнен в единой визуальной системе с проектом `/home/dev/projects/SubFilterAndroid`, адаптированной под Samsung One UI 9 / Android 17 и управление одной рукой:

### 5.1. Визуальные токены
- **Палитра**: фирменный акцент Cobalt/Cyan (`PrimaryLight = #00668B`, `PrimaryDark = #7BD0FF`), чистая иерархия поверхностей `SurfaceLight` (`#FDFBFF`..`#E4E2E9`) и `SurfaceDark` (`#10131B`..`#323640`), опциональный режим **AMOLED чёрный** (`#000000`), поддержка **Material You Dynamic Color** (включена по умолчанию на Android 12+).
- **Семантический светофор (`StatusColors`)**: Success (`#2E7D32` / `#81C784`), Warning (`#ED6C02` / `#FFB74D`), Error (`#D32F2F` / `#E57373`), Neutral (`#75777F` / `#8E9099`).
- **Формы One UI 9 (Squircles)**: внешние сгруппированные карточки `OneUICard` — `24.dp`, внутренние блоки `OneUIInnerContainer` — `16.dp`, диалоги — `16.dp`, чипы и кнопки — `12.dp`, бейджи — `8.dp`.
- **Типографика**: крупный заголовок зоны просмотра `displaySmall` (`36.sp`), секции `titleLarge`/`titleMedium`, служебные тайминги и коды — `FontFamily.Monospace` (`labelSmall`).

### 5.2. Структура экрана телефона (4 вкладки `NavigationBar`)
Верхняя область `OneUITopHeader` содержит заголовок `WatchRinger`, текущий режим, крупную squircle-кнопку запуска/остановки (`60.dp`) и строку светофора `WatchTrafficLightRow` с пульсирующими `StatusBadge`: **Часы**, **HFP**, **Звук**.

1. **Главная (`DashboardScreen`)**:
   - Баннер паузы / уступки / предупреждения OHealth (с кнопкой «Возобновить» после ручной уступки).
   - Переключатель режима `SingleChoiceSegmentedButtonRow` (**Выкл** | **Наблюдение** | **Рабочий**); по умолчанию выключено, переход в «Рабочий» требует подтверждения разрешений, привязки OnePlus Watch 4, выключения опции OHealth и контрольного вызова.
   - Карточка «Пульс пары устройств» (выбранные часы, состояние датчика, возраст свежести по монотонным часам, `Nearby` / облачный транспорт, HFP и мульти-HFP).
   - Карточка «Звук телефона» (фактический рингер, DND, владение, последнее действие и причина, заметная кнопка **«Остановить и вернуть звук»** и подсказка ручного восстановления).
   - Карточка «Быстрые проверки» (тест связи с измерением RTT, обновление HFP, повторный запуск Мастера).
2. **Часы (`PairingScreen`)**:
   - Поиск и привязка узла Wear OS Data Layer (`watch_ringer_sensor_v1`) с проверкой 6-значного кода на обоих экранах.
   - Выбор сопряжённого Bluetooth HFP-устройства (`BluetoothProfile.HEADSET`) отдельно от TicWatch и гарнитур.
   - Чек-лист OHealth («Отключить рингтон входящих вызовов на телефоне» должно быть **ВЫКЛ**) и контрольный вызов.
3. **Журнал (`DiagnosticsScreen`)**:
   - Фильтры по категориям (`Все`, `Датчик`, `Протокол`, `HFP`, `Звук`, `Система`), обезличенная лента событий, диалог **предпросмотра перед ручным экспортом** (копирование/очистка, без автоотправки).
4. **Настройки (`SettingsScreen`)**:
   - Разрешения (`BLUETOOTH_CONNECT`, `POST_NOTIFICATIONS`, опциональный доступ к политике звука только при необходимости, переход к настройкам батареи Samsung «Без ограничений»).
   - Поведение (пауза при второй HFP-гарнитуре, предупреждение о влиянии `RINGER_MODE_SILENT` на звуки уведомлений, интервалы `8с / 20с`, запуск Мастера настройки).
   - Внешний вид (`Системная / Светлая / Тёмная`, `AMOLED чёрный`, `Динамические цвета`).
   - Честная карточка ограничений ОС (Force stop, перезагрузка, отзыв разрешений, ручной возврат звука).
- **Мастер первого запуска (`OnboardingWizardDialog`)**: 4 шага — принцип работы, разрешения, привязка OnePlus Watch 4 + OHealth, старт в безопасном режиме «Наблюдение».

### 5.3. Экран часов (`:wear`, Wear OS Material 3 Expressive)
Чисто чёрная AMOLED-тема (`#000000`) с карточками `#151821` и акцентом `#7BD0FF` в стиле `SubFilterAndroid`:
- `AppScaffold` + `TimeText` + `ScreenScaffold` + `ScalingLazyColumn`.
- Карточка состояния датчика `34` (`Надеты` / `Сняты` / `Неизвестно`, статус датчика и таймаут 5с).
- Карточка подтверждения 6-значного кода привязки (появляется при запросе с телефона).
- `SwitchButton` «Наблюдение» (управление сервисом датчика с видимой остановкой).
- `TitleCard` статуса связанного телефона (`Nearby` / нет связи, `seq`, последний ответ challenge).
- Нижняя `EdgeButton` «Отправить статус» для диагностики связи.

---

## 6. Разрешения, приватность, ограничения ОС и проверки

- **Разрешения `:phone`**: `MODIFY_AUDIO_SETTINGS`, `BLUETOOTH_CONNECT`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `RECEIVE_BOOT_COMPLETED`.
- **Разрешения `:wear`**: `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`.
- **Запрещённые разрешения отсутствуют**: нет доступа к журналу звонков, контактам, микрофону, геолокации, содержимому уведомлений, Accessibility, Dialer/CallScreening, `INTERNET` и `WAKE_LOCK`.
- **Приватность**: экспортируемый журнал содержит только время, категорию, событие, причину, свежесть (мс) и результат API. MAC-адреса, номера телефонов, имена, серийники и данные здоровья не логируются и не экспортируются.
- **Ограничения ОС**: после Force stop, удаления приложения или отзыва разрешений Android не гарантирует автоматический возврат звука — в UI и справке показан ручной возврат штатным переключателем «Звук». В режиме `RINGER_MODE_SILENT` на Samsung могут также приглушаться обычные уведомления.
- **Статус проверок**:
  - Автоматически проверяются в CI/локально: unit-тесты `:core`, сборка debug APK `:phone` и `:wear`, Android Lint, `ktlint`, проверка совпадения `applicationId` / подписи и отсутствия запрещённых разрешений.
  - **Требуют отдельного согласованного сеанса на реальной паре `SM-S918B` + `OPWWE261`**: реальная доставка датчика `34` при выключенном экране/энергосбережении, реальный `setRingerMode(RINGER_MODE_SILENT)` с контрольными звонками и вибрацией часов, замеры задержек (цель <= 5с при снятии/потере HFP и <= 20с по таймауту свежести), поведение в Doze, сосуществование с TicWatch и замер расхода батареи.
