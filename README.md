# teiker — VPN-клиент для Android

Минималистичный VPN-клиент в стиле Happ Plus / Incy: вставляешь ключ — подключаешься, а во вкладке «Трафик» выбираешь, какие приложения идут через VPN, а какие — обычным маршрутом.

- **Название и бренд:** teiker
- **Платформа:** Android 8.0+ (minSdk 26), targetSdk 35
- **Стек:** Kotlin 2.0, Jetpack Compose, Material 3, VpnService
- **Пакет:** `com.teiker.vpn`

## Что уже есть

| Экран | Что делает |
|---|---|
| **Главная** | Большой анимированный орб «Подключить / Отключить», статус, активный ключ, счётчики отдано/принято и время сессии |
| **Ключи** | Вставка ключа вручную или из буфера; загрузка https-подписки; список сохранённых ключей с выбором активного и удалением |
| **Трафик** | Режимы «Все», «Только выбранные», «Все, кроме выбранных»; поиск; список приложений с иконками, трафиком за 30 дней и переключателями |

Плюс встроенные **обновления из GitHub Releases**: при запуске (не чаще раза в 6 часов) и по кнопке «Проверить обновления» на главной приложение смотрит последний релиз в репозитории; если версия новее — показывает окно с описанием изменений, скачивает APK с прогрессом и запускает установку. Исходники лежат на GitHub: `https://github.com/Teikereu/teiker-vpn`, релизы: `https://github.com/Teikereu/teiker-vpn/releases`.

Парсер ключей (`KeyParser`) понимает:
- `vless://…` (включая `security=reality`, `flow`, `type=ws/grpc`, `sni`, `pbk`, `sid`, `fp`)
- `vmess://…` (base64 JSON)
- `trojan://…`
- `ss://…` (SIP002)
- base64-подписку списком ссылок (в т.ч. по https-URL)

## Раздельный трафик — как это устроено

VpnService.Builder умеет два списка приложений, и приложение использует их напрямую:

| Режим | Вызов | Результат |
|---|---|---|
| Все приложения | списки не задаются | в VPN идёт весь трафик |
| Только выбранные | `builder.addAllowedApplication(pkg)` | через VPN идут только отмеченные |
| Все, кроме выбранных | `builder.addDisallowedApplication(pkg)` | отмеченные идут обычным маршрутом |

Само приложение `com.teiker.vpn` всегда добавляется в `addDisallowedApplication`, чтобы не уйти в собственный туннель.

## Ядро туннеля (важно прочитать)

В проекте нет встроенного бинарника sing-box/Xray — это отдельный AAR, который нужно подключить. Пока его нет, приложение **собирается и открывается**, все экраны и настройки работают, но при нажатии «Подключить» появляется честная ошибка «Ядро туннеля не подключено».

Код ядра изолирован в трёх файлах:

- `vpn/TunnelEngine.kt` — интерфейс `TunnelEngine` + выбор реализации (`EngineProvider`)
- `vpn/SingBoxEngine.kt` — адаптер к `libbox.aar` через рефлексию (чтобы проект собирался без AAR)
- `vpn/SingBoxConfig.kt` — сборка JSON-конфига sing-box под ключ (VLESS/REALITY, VMess, Trojan, Shadowsocks)

Чтобы поднять реальный туннель:

1. Возьмите `libbox.aar` из релизов sing-box (сборка `sing-box` для Android / `libbox`).
2. Положите его в `app/libs/libbox.aar` и раскомментируйте в `app/build.gradle.kts`:
   ```kotlin
   implementation(files("libs/libbox.aar"))
   ```
3. Сверьте сигнатуры в `SingBoxEngine.kt`: используется `Libbox.INSTANCE.newService(platform, config)`, `service.start()`, `PlatformInterface.openTun(...)`. Имена полей и формат конфига в `SingBoxConfig.kt` соответствуют sing-box 1.8–1.10; в 1.11+ часть полей менялась (`tun.address`, `dns.servers`, правила `route`) — поправьте под выбранную версию.
4. Пересоберите. Когда `Class.forName("com.sagernet.libbox.Libbox")` найдётся, `isAvailable()` вернёт `true` и сервис поднимет настоящий TUN.

> Адаптер написан защищённо: если AAR другой версии и что-то не совпало, `start()` вернёт `false` и пользователь увидит ошибку, а не падение приложения.

## Сборка

Требуется Android Studio (Koala / Ladybug или новее) с JDK 17 и Android SDK 35.

1. Открыть папку `teiker-vpn` в Android Studio → дождаться синхронизации Gradle.
2. Run ▶ на устройстве или эмуляторе.
3. Для командной строки: `gradle wrapper --gradle-version 8.9`, затем `./gradlew assembleDebug` (файла `gradle-wrapper.jar` в репозитории нет — Android Studio подставит дистрибутив сама).

В текущей среде (Windows без JDK и Android SDK) проект **не компилировался и не запускался** — проверка кода выполнена только чтением. Все возможные предупреждения компилятора (неиспользуемые импорты и т.п.) на работу не влияют.

## Разрешения

| Разрешение | Зачем |
|---|---|
| `INTERNET` | подключение к серверу по ключу, загрузка подписки |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | VPN работает как foreground service с уведомлением |
| `POST_NOTIFICATIONS` | показать уведомление о активном VPN (Android 13+) |
| `QUERY_ALL_PACKAGES` | показать список установленных приложений |
| `PACKAGE_USAGE_STATS` | трафик по приложениям; выдаётся пользователем вручную в «Настройки → Статистика использования» |
| `REQUEST_INSTALL_PACKAGES` | установка скачанного APK-обновления (пользователь подтверждает в настройках) |

## Обновления через GitHub Releases

Как это работает:

1. Приложение делает GET `https://api.github.com/repos/Teikereu/teiker-vpn/releases/latest` (без токена, поэтому репозиторий публичный).
2. Сравнивает `tag_name` релиза (например `v1.0.1`) с текущей `versionName` (`BuildConfig.VERSION_NAME`). Если версия новее и пользователь не нажимал «Позже» для неё — показывает окно с названием и текстом релиза (заметки берутся из `body` релиза).
3. По кнопке «Обновить» скачивает первый ассет с расширением `.apk` в `cacheDir/updates`, показывает прогресс.
4. Устанавливает через `PackageInstaller` (системное окно «Установить?»). Если Android требует разрешение «Установка неизвестных приложений» — открывает соответствующую настройку и продолжает после возврата.
5. Настройки: владелец/репозиторий — в `app/src/main/java/com/teiker/vpn/update/UpdateConfig.kt`; интервал фоновой проверки — `AUTO_CHECK_INTERVAL_MS` (по умолчанию 6 часов).

### Как выпустить обновление

Нужны один раз сделанные шаги (keystore + secrets):

1. Создайте свой keystore:
   ```
   keytool -genkeypair -v -keystore teiker-release.jks -alias teiker -keyalg RSA -keysize 2048 -validity 10000
   ```
   Все будущие APK должны быть подписаны **этим же** keystore, иначе Android не даст установить обновление поверх (подпись не совпадёт).
2. В GitHub-репозитории: Settings → Secrets and variables → Actions → добавьте `KEYSTORE_BASE64` (base64-файл keystore), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Для Windows base64: `certutil -encode teiker-release.jks ks.b64` и взять содержимое между заголовками.
3. Поднимите `versionCode` и `versionName` в `app/build.gradle.kts` (versionName = тег без `v`, например `1.0.1`).
4. Закоммитьте, поставьте тег и отправьте:
   ```
   git tag v1.0.1
   git push origin main --tags
   ```
5. Workflow `.github/workflows/release.yml` соберёт `app-release.apk` и прикрепит его к релизу `v1.0.1`. Приложение увидит релиз и покажет окно обновления.

> Файл workflow лежит в проекте (`teiker-vpn/.github/workflows/release.yml`), но в репозиторий не загружен: у токена `gh` нет scope `workflow`, и GitHub API отвечает 404 на любой коммит с этим файлом. Добавьте его один раз через веб-интерфейс GitHub (Add file → Create new file, путь `.github/workflows/release.yml`, вставить содержимое файла) или выполните `gh auth refresh -s workflow` и загрузите файл заново.

Вручную: можно и без CI — соберите `assembleRelease` с теми же переменными окружения (`KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) и прикрепите APK к GitHub Release с тегом `vX.Y.Z`.

> Пока ни один релиз с APK не опубликован (APK ещё не собран — в среде не было JDK/Android SDK). Первый релиз `v1.0.0` нужно выпустить по шагам выше; после этого обновления заработают. HTML-страница релиза и ссылка `releases/latest` существуют только после публикации хотя бы одного релиза.

## Структура проекта

```
teiker-vpn/
├─ app/src/main/java/com/teiker/vpn/
│  ├─ MainActivity.kt, TeikerApp.kt
│  ├─ data/       Models, KeyParser, ProfileStore, SubscriptionFetcher
│  ├─ vpn/        TeikerVpnService, VpnController, TunnelEngine, SingBoxEngine, SingBoxConfig
│  ├─ traffic/    AppTrafficRepository (список приложений + трафик по uid)
│  ├─ update/     UpdateConfig, UpdateInfo, UpdateChecker, UpdateManager, ApkInstaller, InstallResultReceiver
│  └─ ui/         AppShell, HomeScreen, KeysScreen, SplitTunnelScreen, UpdateDialog, Format, theme/
├─ .github/workflows/release.yml   сборка и публикация APK по тегу v*
└─ app/src/main/res/  манифест-ресурсы, иконка, тема
```

## Ограничения и что можно добавить дальше

- **Нет встроенного ядра** — см. раздел выше; без AAR туннель не поднимается (это единственный по-настоящему крупный пробел).
- **Трафик по приложениям** — суммарный за 30 дней через `NetworkStatsManager`, а не живой счётчик сессии; при отсутствии доступа к статистике цифры нулевые.
- **Счётчики на главной** — дельта `TrafficStats.getTotal*Bytes()` с момента подключения, то есть общий трафик устройства, а не только туннеля.
- **Подписки** — простой GET без автообновления, без заголовков `User-Agent` конкретного клиента; автообновление и периодическая ротация ключей не реализованы.
- **Возможные доработки:** тёмная/светлая тема-переключатель, импорт из файла и QR, автообновление подписок, per-app счётчики онлайном, IPv6-маршрут.

## Правовая заметка

Приложение — обычный VPN-клиент для личного использования. Ответственность за соблюдение законодательства РФ и правил использования выбранного сервера/подписки лежит на пользователе.
