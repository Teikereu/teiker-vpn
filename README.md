<p align="center">
  <img src="docs/banner.png" alt="teiker — VPN-клиент для Android" width="100%">
</p>

<p align="center">
  <b>Вставил ключ — подключился. А что идёт через VPN, а что обычным маршрутом — решаете вы.</b>
</p>

<p align="center">
  <a href="https://github.com/Teikereu/teiker-vpn/releases/latest"><img src="https://img.shields.io/github/v/release/Teikereu/teiker-vpn?style=for-the-badge&color=5B8CFF&labelColor=101827" alt="Последний релиз"></a>
  <a href="https://github.com/Teikereu/teiker-vpn/releases"><img src="https://img.shields.io/github/downloads/Teikereu/teiker-vpn/total?style=for-the-badge&color=22D3EE&labelColor=101827" alt="Скачивания"></a>
  <a href="https://github.com/Teikereu/teiker-vpn/commits/main"><img src="https://img.shields.io/github/last-commit/Teikereu/teiker-vpn?style=for-the-badge&color=7C5CFF&labelColor=101827" alt="Последний коммит"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-34D399?style=for-the-badge&logo=android&logoColor=white&labelColor=101827" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Kotlin-2.0-7C5CFF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=101827" alt="Kotlin 2.0">
</p>

<p align="center">
  <a href="https://github.com/Teikereu/teiker-vpn/releases/latest"><b>⬇️ Скачать APK</b></a> ·
  <a href="#скриншоты">Скриншоты</a> ·
  <a href="#возможности">Возможности</a> ·
  <a href="#контроль-трафика">Контроль трафика</a> ·
  <a href="#сборка">Сборка</a>
</p>

---

## Скриншоты

<p align="center">
  <img src="docs/screens.png" alt="Экраны teiker: Главная, Ключи, Контроль трафика" width="100%">
</p>

<p align="center"><sub>Главная · Ключи · Контроль трафика — макеты, повторяющие интерфейс приложения один в один</sub></p>

<table align="center">
  <tr>
    <td align="center"><img src="docs/screens/home.png" width="250" alt="Главная"><br><b>Главная</b><br><sub>орб подключения, счётчики, время сессии</sub></td>
    <td align="center"><img src="docs/screens/keys.png" width="250" alt="Ключи"><br><b>Ключи</b><br><sub>ключи и подписки в один шаг</sub></td>
    <td align="center"><img src="docs/screens/traffic.png" width="250" alt="Контроль трафика"><br><b>Контроль трафика</b><br><sub>что в VPN, а что мимо</sub></td>
  </tr>
</table>

## Возможности

| | |
|---|---|
| 🔑 **Ключ → подключение** | Вставьте ключ `vless://`, `vmess://`, `trojan://`, `ss://` или https-ссылку на подписку. Подписки разбираются в форматах Xray JSON (Happ/v2rayNG-совместимые панели), base64-списка ссылок и обычного списка. Для панелей с привязкой к устройству (Remnawave и др.) приложение автоматически отправляет HWID-заголовки (`x-hwid`, `x-device-os`, …), показывает объявления панели и сообщения вроде «Достигнут лимит устройств». |
| 🧭 **Контроль трафика по приложениям** | Три режима: «Все», «Только выбранные», «Все, кроме выбранных». Реализовано на уровне Android `VpnService.Builder` — `addAllowedApplication` / `addDisallowedApplication`. У каждого приложения — его оригинальная иконка с телефона, а кнопка «Добавить своё приложение» открывает список приложений устройства с поиском (иконка и название подтягиваются автоматически). |
| ⚡ **Проверка пинга серверов** | У каждого сервера во вкладке «Ключи» — бейдж с задержкой TCP-подключения к host:port: зелёный до 120 мс, жёлтый до 350 мс, красный — дальше или «нет ответа». Кнопка «Проверить пинг» проверяет все серверы параллельно, тап по бейджу — перепроверяет один. После добавления подписки пинг считается автоматически. |
| 📊 **Статистика** | Трафик каждого приложения за 30 дней, счётчики «Отдано / Принято» и время сессии на главной. |
| 🔄 **Обновления из GitHub** | Приложение само смотрит последний релиз в этом репозитории и показывает окно «Доступно обновление» с описанием изменений. Обновление ставится из приложения — без магазина. |
| 🌙 **Тёмный неоновый дизайн** | Jetpack Compose + Material 3: круглый градиентный орб с пульсацией и значком питания строго по центру, стеклянные карточки, тёмная палитра. |
| 🪶 **Без лишнего** | Kotlin 2.0, minSdk 26 (Android 8.0+), targetSdk 35, без рекламы и трекеров. |

## Установка

1. Откройте [раздел Releases](https://github.com/Teikereu/teiker-vpn/releases/latest) и скачайте последний APK (`teiker-1.0.8.apk` или новее, ~88 МБ).
2. Разрешите установку из неизвестных источников и установите APK.
3. Откройте вкладку **«Ключи»**, вставьте ключ (или ссылку на подписку) и нажмите **«Добавить»**.
4. Перейдите на **«Главную»** и нажмите большую кнопку подключения.
5. Во вкладке **«Трафик»** выберите, какие приложения идут через VPN, а какие — обычным маршрутом.

> ✅ **Начиная с 1.0.4 ядро туннеля встроено** — это sing-box (libbox 1.14.12), подключённый Gradle-зависимостью с JitPack. В APK упакована только архитектура `arm64-v8a` (все современные телефоны), поэтому файл весит ~88 МБ. Подробности — в разделе [«Ядро туннеля»](#ядро-туннеля) ниже.

## Контроль трафика

| Режим | Что вызывает приложение | Что получается |
|---|---|---|
| **Все приложения** | списки не задаются | весь трафик идёт через VPN |
| **Только выбранные** | `builder.addAllowedApplication(pkg)` | через VPN идут только отмеченные приложения |
| **Все, кроме выбранных** | `builder.addDisallowedApplication(pkg)` | отмеченные приложения идут мимо VPN, остальные — через VPN |

Само приложение `com.teiker.vpn` всегда исключается из туннеля, чтобы не уйти в собственный маршрут. Список приложений и их трафик берутся из `PackageManager` и `NetworkStatsManager` (нужно выдать разрешение «Статистика использования» — приложение само предложит).

## Обновления через GitHub Releases

1. Приложение запрашивает `https://api.github.com/repos/Teikereu/teiker-vpn/releases/latest` при запуске (не чаще раза в 6 часов) и по кнопке «Проверить обновления · vX.Y.Z» на главной.
2. Сравнивает тег релиза (`v1.0.8`) с установленной версией и показывает окно с названием и заметками релиза.
3. По «Обновить» скачивает APK-ассет с прогресс-баром и запускает системную установку через `PackageInstaller` (при необходимости предлагает разрешить «Установка неизвестных приложений» и продолжает после возврата).

**Как выпустить обновление:** поднимите `versionCode` и `versionName` в [`app/build.gradle.kts`](app/build.gradle.kts), закоммитьте, поставьте тег `v1.0.1` и отправьте — или соберите `assembleRelease` вручную и прикрепите APK к релизу:

```bash
gh release create v1.0.8 app-release.apk --title "teiker 1.0.8" --notes "Что нового"
```

Все APK должны быть подписаны одним и тем же ключом (иначе Android откажется ставить обновление поверх). Секреты CI (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) уже добавлены в репозиторий; workflow — `.github/workflows/release.yml`.

<details>
<summary><b>Как собрать и как устроен проект</b> (нажмите, чтобы развернуть)</summary>

### Сборка

Требуется JDK 17, Android SDK 35 и Gradle 8.9 (Android Studio Ladybug+ подойдёт):

```bash
# из папки teiker-vpn
gradle wrapper --gradle-version 8.9
./gradlew :app:assembleDebug        # debug-APK для проверки
```

Для release-сборки задайте переменные окружения `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` и выполните:

```bash
./gradlew :app:assembleRelease
```

**Проверено:** release-сборка `1.0.8` собрана Gradle 8.9 + JDK 17 + Android SDK 35 (`BUILD SUCCESSFUL`) и подписана release-keystore; APK проверен `apksigner verify` (схема v2, подписант `CN=teiker`) и `aapt2 dump badging` (`com.teiker.vpn`, versionCode `9`, versionName `1.0.8`, native-code `arm64-v8a`, размер ~88,5 МБ). Готовый файл приложен к релизу `v1.0.8`.

### Ядро туннеля

Начиная с 1.0.4 в APK встроено ядро **sing-box — libbox 1.14.12** (`io.nekohasekai.libbox`). Подключается Gradle-зависимостью `com.github.singbox-libbox:libbox-android:1.14.12` с JitPack (репозиторий `singbox-libbox/libbox-android`). AAR весит ~114 МБ на 4 ABI, поэтому в APK через `abiFilters` попадает только `arm64-v8a` — файл ~88 МБ вместо ~317 МБ.

Как устроено:

- [`vpn/TunnelEngine.kt`](app/src/main/java/com/teiker/vpn/vpn/TunnelEngine.kt) — интерфейс `TunnelEngine` и выбор реализации;
- [`vpn/SingBoxEngine.kt`](app/src/main/java/com/teiker/vpn/vpn/SingBoxEngine.kt) — запуск ядра: `Libbox.setup(SetupOptions)` → `Libbox.newCommandServer(handler, platform)` → `start()` → `startOrReloadService(json, OverrideOptions())`; реализация `PlatformInterface`: `openTun` создаёт TUN через сервис, `autoDetectInterfaceControl` вызывает `protect(fd)`, `getInterfaces` отдаёт ядру список интерфейсов из `ConnectivityManager`, `startDefaultInterfaceMonitor` слушает сеть по умолчанию;
- [`vpn/SingBoxConfig.kt`](app/src/main/java/com/teiker/vpn/vpn/SingBoxConfig.kt) — JSON-конфиг sing-box 1.14 под ключ: TUN-инбаунд, DNS (`udp 1.1.1.1` через proxy + `local`), VLESS/REALITY, VMess, Trojan, Shadowsocks, WS/gRPC/HTTP-транспорт, правила `sniff` → `hijack-dns` → `ip_is_private → direct`;
- [`vpn/TeikerVpnService.kt`](app/src/main/java/com/teiker/vpn/vpn/TeikerVpnService.kt) — `createTun(TunOptions)`: собирает `VpnService.Builder` (адреса, маршруты, DNS, `addAllowedApplication`/`addDisallowedApplication` для раздельного трафика), вызывает `establish()` и отдаёт файловый дескриптор TUN ядру.

Ядро взято из сторонней сборки `singbox-libbox/libbox-android` (SHA-256 AAR `32afbb74…fa46`), а не из официального релиза sing-box — при желании версию можно поднять в `app/build.gradle.kts`.

### Разрешения

| Разрешение | Зачем |
|---|---|
| `INTERNET` | подключение к серверу по ключу, загрузка подписки |
| `ACCESS_NETWORK_STATE` | отслеживание сети по умолчанию: без него ядро не узнаёт интерфейс, к которому привязывать исходящие сокеты, и трафик не идёт |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | VPN работает как foreground service с уведомлением |
| `POST_NOTIFICATIONS` | показать уведомление об активном VPN (Android 13+) |
| `QUERY_ALL_PACKAGES` | список установленных приложений |
| `PACKAGE_USAGE_STATS` | трафик по приложениям (выдаётся в «Настройки → Статистика использования») |
| `REQUEST_INSTALL_PACKAGES` | установка APK-обновления |

### Структура проекта

```
teiker-vpn/
├─ app/src/main/java/com/teiker/vpn/
│  ├─ MainActivity.kt, TeikerApp.kt
│  ├─ data/       Models, KeyParser, ProfileStore, SubscriptionFetcher, SubscriptionParser, PingManager
│  ├─ vpn/        TeikerVpnService, VpnController, TunnelEngine, SingBoxEngine, SingBoxConfig, LocalResolver, EngineLog
│  ├─ traffic/    AppTrafficRepository (список приложений + трафик по uid)
│  ├─ update/     UpdateConfig, UpdateInfo, UpdateChecker, UpdateManager, ApkInstaller, InstallResultReceiver
│  └─ ui/         AppShell, HomeScreen, KeysScreen, SplitTunnelScreen, UpdateDialog, Format, theme/
├─ .github/workflows/release.yml   сборка и публикация APK по тегу v*
├─ docs/          баннер и скриншоты для этой страницы
└─ app/src/main/res/  иконка, тема, строки
```

### Если что-то не работает

- **Конфиг отклоняется ядром, VPN не стартует** — исправлено в 1.0.7: в sing-box 1.14.12 без `route.default_domain_resolver` конфиг отклоняется с фатальной ошибкой `missing route.default_domain_resolver or domain_resolver in dial fields`, поэтому сервис не запускался. Теперь в `route` добавлен `default_domain_resolver: "local"`; конфиг проверен реальным `sing-box check` 1.14.12 для VLESS/VMess/Trojan/Shadowsocks и транспортов WS/gRPC/HTTP.
- **«Подключено», но трафик не идёт** — исправлено в 1.0.8 (главная причина): монитор сети отдавал ядру **наш собственный TUN-интерфейс** как сеть по умолчанию. На Android 9+ `registerDefaultNetworkCallback` сообщает приложению и VPN-сеть (это же отмечено в sing-box-for-android `DefaultNetworkListener`), а наш `onAvailable` её не фильтровал. Ядро через `auto_detect_interface` привязывало к `tun0` исходящие сокеты — пакеты уходили обратно в TUN, и получалось «подключено, но ничего не грузится». Теперь монитор подписывается через `requestNetwork` / `registerBestMatchingNetworkCallback` (Android 9+), игнорирует VPN-сети в колбэках и сбрасывает интерфейс только при потере именно своей сети. Также в 1.0.8: исправлен раздельный трафик «Только выбранные» (раньше `addDisallowedApplication` вызывался после `addAllowedApplication` и `VpnBuilder` бросал исключение), `findConnectionOwner` реализован через `ConnectivityManager.getConnectionOwnerUid`, уровень логов ядра поднят до `info`. Ранее в 1.0.6: `getInterfaces()` возвращал `null`, и ядро не получало ни одного интерфейса; теперь отдаёт интерфейсы из `ConnectivityManager`, а `localDNSTransport()` возвращает системный резолвер Android (`LocalResolver`).
- **Карточка «Журнал ядра» на главной** — начиная с 1.0.8 при подключении внизу главной виден хвост журнала sing-box (файл `files/teiker.log`, уровень `info`); кнопка «Скопировать журнал» кладёт текст в буфер — пришлите его разработчику, если VPN снова не заработает.
- **Подписка вернула «App not supported»** — панели вроде Remnawave проверяют устройство по HWID-заголовкам (`x-hwid`, `x-device-os`, `x-device-type`, `x-device-model`, `x-ver-os`). Начиная с 1.0.2 приложение отправляет их автоматически (постоянный HWID хранится в SharedPreferences) и разбирает ответ Xray JSON — серверы с названиями стран и городов появляются в списке «Ключи».
- **«Достигнут лимит устройств» / «Удалите старое устройство в боте»** — в подписке включён лимит устройств HWID. Удалите старое устройство в боте сервиса и нажмите «Добавить» ещё раз; приложение зарегистрируется как новое устройство.
- **«Прошлый запуск завершился ошибкой»** — на главной появляется карточка со стеком последнего падения (файл `files/last_crash.txt`); текст можно скопировать и прислать разработчику.
- **«Ошибка запуска ядра» / «Не удалось подключиться»** — текст под ядром sing-box (например, ошибка конфигурации ключа или отказ сервера) выводится в баннере на главной как есть; пришлите его разработчику.

### Ограничения

- В APK только `arm64-v8a` (все современные телефоны; x86/armeabi-v7a не упакованы, чтобы файл был ~88 МБ вместо ~320 МБ).
- Трафик по приложениям — суммарный за 30 дней через `NetworkStatsManager`, а не живой счётчик сессии.
- Счётчики на главной — дельта `TrafficStats.getTotal*Bytes()` с момента подключения (общий трафик устройства, не только туннеля).
- Подписки — простой GET без автообновления; ротация ключей не реализована.
- Запуск на реальном устройстве/эмуляторе при сборке не выполнялся — проверены компиляция, подпись и метаданные APK; работоспособность туннеля на конкретном устройстве не тестировалась.

</details>

## Правовая заметка

Приложение — обычный VPN-клиент для личного использования. Ответственность за соблюдение законодательства и правил использования выбранного сервера или подписки лежит на пользователе.

<p align="center"><sub>Сделано с ❤️ для <b>teiker</b> · Kotlin · Jetpack Compose · Material 3</sub></p>
