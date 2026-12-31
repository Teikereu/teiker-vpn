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
| 🌙 **Дизайн TeikerVPN** | Jetpack Compose + Material 3: глубокий midnight-фон с «северным сиянием», стеклянные карточки с градиентной рамкой, орб подключения с вращающейся градиентной орбитой (значок питания строго по центру), плавающая нижняя панель, новый знак бренда (разомкнутое кольцо + буква T-стрелка). Начиная с 1.0.16 приложение называется **TeikerVPN**. |
| 🪶 **Без лишнего** | Kotlin 2.0, minSdk 26 (Android 8.0+), targetSdk 35, без рекламы и трекеров. |

## Установка

1. Откройте [раздел Releases](https://github.com/Teikereu/teiker-vpn/releases/latest) и скачайте последний APK (`teiker-1.0.16.apk` или новее, ~55 МБ).
2. Разрешите установку из неизвестных источников и установите APK.
3. Откройте вкладку **«Ключи»**, вставьте ключ (или ссылку на подписку) и нажмите **«Добавить»**.
4. Перейдите на **«Главную»** и нажмите большую кнопку подключения.
5. Во вкладке **«Трафик»** выберите, какие приложения идут через VPN, а какие — обычным маршрутом.

> ✅ **Начиная с 1.0.9 ядро туннеля — Xray-core** (`libv2ray.aar` из 2dust/AndroidLibXrayLite v26.12.31), он поддерживает транспорт XHTTP, REALITY, WS, gRPC, HTTP/2 и HTTPUpgrade. В APK упакована только архитектура `arm64-v8a` (все современные телефоны), поэтому файл весит ~55 МБ. Подробности — в разделе [«Ядро туннеля»](#ядро-туннеля) ниже.

## Контроль трафика

| Режим | Что вызывает приложение | Что получается |
|---|---|---|
| **Все приложения** | списки не задаются | весь трафик идёт через VPN |
| **Только выбранные** | `builder.addAllowedApplication(pkg)` | через VPN идут только отмеченные приложения |
| **Все, кроме выбранных** | `builder.addDisallowedApplication(pkg)` | отмеченные приложения идут мимо VPN, остальные — через VPN |

Само приложение `com.teiker.vpn` всегда исключается из туннеля, чтобы не уйти в собственный маршрут. Список приложений и их трафик берутся из `PackageManager` и `NetworkStatsManager` (нужно выдать разрешение «Статистика использования» — приложение само предложит).

## Обновления через GitHub Releases

1. Приложение запрашивает `https://api.github.com/repos/Teikereu/teiker-vpn/releases/latest` при запуске (не чаще раза в 6 часов) и по кнопке «Проверить обновления · vX.Y.Z» на главной.
2. Сравнивает тег релиза (`v1.0.16`) с установленной версией и показывает окно с названием и заметками релиза.
3. По «Обновить» скачивает APK-ассет с прогресс-баром и запускает системную установку через `PackageInstaller` (при необходимости предлагает разрешить «Установка неизвестных приложений» и продолжает после возврата).

**Как выпустить обновление:** поднимите `versionCode` и `versionName` в [`app/build.gradle.kts`](app/build.gradle.kts), закоммитьте, поставьте тег `v1.0.1` и отправьте — или соберите `assembleRelease` вручную и прикрепите APK к релизу:

```bash
gh release create v1.0.16 app-release.apk --title "TeikerVPN 1.0.16" --notes "Что нового"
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

**Проверено:** release-сборка `1.0.16` (TeikerVPN — новый дизайн, новая иконка, полный конфиг подписки) собрана Gradle 8.9 + JDK 17 + Android SDK 35 (`BUILD SUCCESSFUL`) и подписана release-keystore; APK проверен `apksigner verify` (схема v2, подписант `CN=teiker`) и `aapt2 dump badging` (`com.teiker.vpn`, application-label `TeikerVPN`, versionCode `17`, versionName `1.0.16`, native-code `arm64-v8a`, размер ~54,7 МБ). Готовый файл приложен к релизу `v1.0.16`. Конфиг Xray проверен реальным `xray run -test` версии 26.12.31 (полный конфиг подписки с tun/dns/routing, балансировщиком AUTO и аутбауном VLESS+XHTTP/TLS — `Configuration OK`).

### Ядро туннеля

Начиная с 1.0.9 в APK встроено ядро **Xray-core** — `libv2ray.aar` из `2dust/AndroidLibXrayLite` v26.12.31 (SHA-256 AAR `bb419960…5f99e`), лежит в `app/libs/` (в git не хранится — Gradle-задание `downloadLibV2rayAar` скачивает файл само при первой сборке). Это то же ядро, что в v2rayNG. Причина смены: sing-box (libbox 1.14.12) **не поддерживает транспорт XHTTP** (`unknown transport type: xhttp`), а подписки панелей вроде Remnawave / 5G VPN отдают ключи VLESS с `network=xhttp` — без XHTTP туннель с таким ключом не поднимается. AAR мульти-ABI, поэтому в APK через `abiFilters` попадает только `arm64-v8a` — файл ~55 МБ.

Как устроено:

- [`vpn/TunnelEngine.kt`](app/src/main/java/com/teiker/vpn/vpn/TunnelEngine.kt) — интерфейс `TunnelEngine` и выбор реализации;
- [`vpn/XrayEngine.kt`](app/src/main/java/com/teiker/vpn/vpn/XrayEngine.kt) — запуск ядра: `Seq.setContext` → `Libv2ray.initCoreEnv` → `Libv2ray.newCoreController(handler)` → `CoreController.startLoop(json, tunFd)`; Xray читает fd из `xray.tun.fd` и создаёт свой TUN-inbound; также регистрирует `ProcessFinder` (`ConnectivityManager.getConnectionOwnerUid`);
- [`vpn/XrayConfig.kt`](app/src/main/java/com/teiker/vpn/vpn/XrayConfig.kt) — JSON-конфиг Xray 26.x под ключ: inbound `tun` + sniffing, VLESS (XHTTP/REALITY/WS/gRPC/HTTP/HTTPUpgrade), VMess, Trojan, Shadowsocks (плоский формат `settings`), DNS-модуль (`dns-module`, DoH через прокси), правила: DNS из tun → `dns-out`, DNS-модуль → `proxy`, UDP/443 → `block`, приватные диапазоны → `direct`, остальное → `proxy`;
- [`vpn/EngineLog.kt`](app/src/main/java/com/teiker/vpn/vpn/EngineLog.kt) — журнал `files/teiker.log` + файл ошибок Xray `files/xray-error.log`;
- [`vpn/TeikerVpnService.kt`](app/src/main/java/com/teiker/vpn/vpn/TeikerVpnService.kt) — `createTun()`: собирает `VpnService.Builder` (172.19.0.1/30, IPv6, маршруты 0/0, DNS 1.1.1.1, `addAllowedApplication`/`addDisallowedApplication` для раздельного трафика), вызывает `establish()` и передаёт fd ядру; сам `com.teiker.vpn` всегда исключён из туннеля.

Конфиг проверяется реальным `xray run -test` версии 26.12.31: VLESS+XHTTP/TLS, VLESS+REALITY+WS, VMess, Trojan, Shadowsocks — `Configuration OK`.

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
│  ├─ vpn/        TeikerVpnService, VpnController, TunnelEngine, XrayEngine, XrayConfig, EngineLog
│  ├─ traffic/    AppTrafficRepository (список приложений + трафик по uid)
│  ├─ update/     UpdateConfig, UpdateInfo, UpdateChecker, UpdateManager, ApkInstaller, InstallResultReceiver
│  └─ ui/         AppShell, HomeScreen, KeysScreen, SplitTunnelScreen, UpdateDialog, Format, theme/
├─ .github/workflows/release.yml   сборка и публикация APK по тегу v*
├─ docs/          баннер и скриншоты для этой страницы
└─ app/src/main/res/  иконка, тема, строки
```

### Если что-то не работает

- **После обновления при запуске появлялось окно «Обновление установлено» с кнопкой «Открыть заново», которая ничего не делала** — исправлено в 1.0.21: после установки APK система сама перезапускает процесс приложения, чтобы доставить broadcast результата (`InstallResultReceiver` → `UpdateManager.onInstalled(context)`), поэтому приложение уже работает на новой версии. Теперь `onInstalled` сравнивает установленную версию пакета с `BuildConfig.VERSION_NAME`: если они совпадают — состояние сбрасывается в `Idle`, лишнее окно не показывается. Если старый процесс всё ещё жив с прежней версией (редкий случай), окно появляется, но кнопка «Перезапустить» теперь реально перезапускает приложение: открывает главный экран заново (`FLAG_ACTIVITY_NEW_TASK | CLEAR_TASK`) и завершает старый процесс (`killProcess`/`exit(0)`), рядом кнопка «Позже».
- **Обновления и журнал ядра (1.0.20)**: при фоновой проверке обновлений (раз в 6 часов при запуске) больше не выскакивает большое окно — над нижней панелью появляется компактная плашка «Вышло новое обновление · TeikerVPN X.Y.Z · нажмите, чтобы посмотреть». Тап по плашке открывает окно «Что нового», крестик откладывает эту версию. При ручной проверке («Проверить обновления» на главной или в настройках) окно «Что нового» открывается сразу. **Журнал ядра** перенесён с главного экрана в новую вкладку **«Настройки»** (четвёртая вкладка нижней панели): там же кнопка «Проверить обновления», журнал с кнопкой «Скопировать» (обновляется каждые 2 секунды, моноширинный шрифт, прокрутка), блок «Прошлый запуск завершился ошибкой» с кнопкой «Очистить» и карточка «О приложении».
- **При установке обновления Android показывает окно Google Play Защита «Рекомендуется проверка приложения» / «Play Защита никогда не проверяла это приложение»** — это стандартная системная проверка Android для APK, установленных не из Play Маркета, а не ошибка TeikerVPN. Отключить её из кода приложения нельзя (окно рисует Google Play Защита, а не установщик). Нажмите «Проверить» — Google просканирует APK и предложит «Всё равно установить»; установка продолжится поверх текущей версии. Чтобы окно больше не появлялось: Google Play → профиль → Play Защита → шестерёнка → выключить «Сканировать приложения Play Защитой» (название может отличаться на разных прошивках). Начиная с 1.0.19 это пояснение показывается прямо в окне «Установка обновления».
- **Новогоднее оформление (1.0.18)**: в сезон с 15 декабря по 15 января включаются снегопад на фоне, золотое свечение, плашка «С Новым годом!» под шапкой главной, золотая подсветка активной вкладки нижней панели, а также праздничная версия иконки (снежная шапка на перекладине T, золотая звезда в разрыве кольца, снежинки) — adaptive icon, monochrome-иконка и знак бренда в интерфейсе обновлены одинаково. Окно «Что нового» переписано: собственный Dialog с золотой рамкой, шапкой «Что нового · TeikerVPN X.Y.Z», плашками версии и размера APK, прокручиваемым списком изменений (заголовки, пункты с маркерами, **жирный** текст) и крупными кнопками «Обновить»/«Позже»; так же оформлены окна загрузки, разрешения, ошибки и «обновлений нет».
- **В 1.0.16 кнопка включения была смещена влево, а шапка заходила под статус-бар** — исправлено в 1.0.17: колонка орба получила `Modifier.fillMaxWidth()` (раньше сжималась по ширине орба 292dp и вставала к левому краю родителя — центр съезжал на ~14dp), а к области контента в `AppShell` добавлен `statusBarsPadding()`, потому что окно работает в edge-to-edge (`enableEdgeToEdge`).
- **Ключ `⚡️AUTO | Умный автовыбор` не подключался: ядро стартует, `XHTTP is dialing to tcp:…:24443`, дальше `TLS handshake timeout` / `context deadline exceeded`** — исправлено в 1.0.15: раньше приложение брало из Xray JSON подписки только один первый аутбаунд (`proxy`) и отбрасывало остальное. В конфиге Happ-совместимой панели «умный автовыбор» — это пул аутбаунов (`proxy`, `pool…`) + балансировщик `AUTO` (`leastLoad` по `observatory`/`burstObservatory`): клиент сам переключается на живой сервер пула. Теперь приложение сохраняет конфиг подписки **целиком** (`params.rawConfig`) и запускает его так же, как Happ/Incy/v2rayNG: оставляет все аутбауны (старый `settings.vnext` переводится в плоский `settings`), балансировщик, observatory, dns и routing панели; меняет только `log`, `inbounds` (наш TUN) и добавляет в начало routing правило DNS из TUN → `dns-out` (+ создаёт `dns-out`, если его нет). Профили из подписки — по одному на конфигурацию; старые ключи из 1.0.12–1.0.14 автоматически обновляются из подписки при подключении. Если сервер из пула заблокирован DPI (TCP открывается, а TLS-рукопожатие до него не отвечает — проверено и с компьютера, и в приложении), ядро теперь просто берёт другой сервер пула, как это делают другие клиенты.
- **Ядро запустилось, но в журнале Xray `Post "https://1.1.1.1/dns-query": context deadline exceeded`** — исправлено в 1.0.14: DNS-модуль Xray использовал DoH `https://1.1.1.1/dns-query` через прокси-аутбаунд (XHTTP), и эти запросы не проходили. Теперь DNS настроен как в самой подписке панели: обычные серверы `1.1.1.1` и `1.0.0.1`, `queryStrategy: UseIPv4`, запросы DNS-модуля маршрутизируются через прокси. Дополнительно: после подключения приложение само проверяет туннель (`measureDelay` до google) и пишет результат в «Журнал ядра» («проверка через туннель: N мс» или текст ошибки); в журнал добавлена сводка аутбаунда (network/security/sni/path/host/mode/alpn), а объём показываемого журнала увеличен до 4000 символов.
- **Ошибка Xray «xray.xudp.basekey: invalid value (BaseKey must be 32 bytes): … len 30»** — исправлено в 1.0.13: ключ XUDP в 1.0.11–1.0.12 кодировался через `android.util.Base64.encodeToString` без флага `NO_WRAP`, который дописывает в конец строки `\n`; на устройстве Go-декодер к тому же останавливался на 30 байтах. Теперь ключ генерируется через `java.util.Base64.getUrlEncoder().withoutPadding()` (API 26+, никаких переносов строк), проверяется строгим шаблоном `^[A-Za-z0-9_-]{43}$` и декодированием в 32 байта; старый ключ с пробелами/переносом автоматически перегенерируется.
- **Ключ из подписки не подключался, хотя в других клиентах (Incy, Happ) работает** — в 1.0.12 приложение, как Happ/Incy/v2rayNG, сохраняет исходный Xray-аутбаунд из подписки целиком (`params.rawOutbound`) и строит конфиг прямо из него: все параметры панели (path, host, mode, extra, alpn, fingerprint, flow и т.д.) сохраняются без потерь. Старый формат Xray (`settings.vnext` / `settings.servers`) переводится в новый плоский формат, `security` при необходимости выводится из `tlsSettings`/`realitySettings`. На вкладке «Ключи» появилась кнопка **«Обновить подписку»**, а при подключении сохранённый ключ без `rawOutbound` автоматически обновляется из последней подписки (ошибка обновления подключению не мешает).
- **Ошибка Xray «common/xudp: xray.xudp.basekey: invalid value (BaseKey must be 32 bytes)»** — исправлено в 1.0.11: Xray принимает ключ XUDP только как base64url без паддинга от ровно 32 байт (`base64.RawURLEncoding`). В 1.0.9–1.0.10 сохранялись 32 hex-символа (в base64url это 24 байта), и ядро не стартовало. Теперь ключ генерируется как base64url(SecureRandom 32 байта), а невалидный старый ключ из SharedPreferences перегенерируется автоматически. Проверено на `xray run -test`/исходниках Xray-core `common/xudp/xudp.go`.
- **Ошибка Xray «vless without TLS or other encryption is prohibited unless the server address is a private IP or domain»** — исправлено в 1.0.10: в `streamSettings` не хватало поля `"security": "tls"` / `"security": "reality"`. Xray включает TLS только по этому полю (одного `tlsSettings` мало), и без него считал VLESS незашифрованным и отклонял конфиг. Теперь `security` выставляется вместе с `tlsSettings`/`realitySettings`, конфиг проверен `xray run -test` 26.12.31 на реальном домене ключа.
- **Ключ с транспортом XHTTP (xhttp/tls) не работал** — исправлено в 1.0.9: ядро sing-box (libbox 1.14.12) не поддерживает XHTTP (`unknown transport type: xhttp`) — в его конфиге транспорт просто отбрасывался, и VLESS шёл поверх обычного TCP/TLS, чего сервер не понимает. Ядро заменено на Xray-core (`AndroidLibXrayLite` v26.12.31), конфиг собирается в `XrayConfig.kt` (XHTTP, REALITY, WS, gRPC, HTTP/2, HTTPUpgrade, VMess, Trojan, Shadowsocks) и проверен `xray run -test` 26.12.31.
- **Конфиг отклоняется ядром, VPN не стартует** — в 1.0.9 ошибка ядра Xray выводится в баннере и в карточке «Журнал ядра» (`files/teiker.log` + `files/xray-error.log`).
- **«Подключено», но трафик не идёт** — в 1.0.8 исправлен монитор сети (раньше приложению и VPN-сеть отдавалась как default interface, и sing-box привязывал сокеты к `tun0`); сейчас мониторингом сети занимается сам Xray внутри TUN-inbound, а `com.teiker.vpn` всегда исключён из туннеля.
- **Карточка «Журнал ядра» на главной** — начиная с 1.0.8 при подключении внизу главной виден хвост журнала ядра (`files/teiker.log`, с 1.0.9 — плюс ошибки Xray из `files/xray-error.log`); кнопка «Скопировать журнал» кладёт текст в буфер — пришлите его разработчику, если VPN снова не заработает.
- **Подписка вернула «App not supported»** — панели вроде Remnawave проверяют устройство по HWID-заголовкам (`x-hwid`, `x-device-os`, `x-device-type`, `x-device-model`, `x-ver-os`). Начиная с 1.0.2 приложение отправляет их автоматически (постоянный HWID хранится в SharedPreferences) и разбирает ответ Xray JSON — серверы с названиями стран и городов появляются в списке «Ключи».
- **«Достигнут лимит устройств» / «Удалите старое устройство в боте»** — в подписке включён лимит устройств HWID. Удалите старое устройство в боте сервиса и нажмите «Добавить» ещё раз; приложение зарегистрируется как новое устройство.
- **«Прошлый запуск завершился ошибкой»** — на главной появляется карточка со стеком последнего падения (файл `files/last_crash.txt`); текст можно скопировать и прислать разработчику.
- **«Ошибка запуска ядра» / «Не удалось подключиться»** — текст ошибки ядра Xray (например, ошибка конфигурации ключа или отказ сервера) выводится в баннере на главной как есть; пришлите его разработчику.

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
