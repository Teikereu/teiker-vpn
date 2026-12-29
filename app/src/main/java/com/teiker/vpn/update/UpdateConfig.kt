package com.teiker.vpn.update

/**
 * Настройки источника обновлений.
 * Приложение смотрит последний релиз в GitHub-репозитории и предлагает установить APK из его ассетов.
 * Репозиторий должен быть публичным (GitHub API без токена).
 */
object UpdateConfig {

    /** Владелец репозитория на GitHub (логин). */
    const val GITHUB_OWNER = "Teikereu"

    /** Имя репозитория, в релизах которого лежит APK. */
    const val GITHUB_REPO = "teiker-vpn"

    /** Расширение APK-ассета в релизе. */
    const val APK_ASSET_EXTENSION = ".apk"

    /** Как часто проверять обновления в фоне, мс (6 часов). */
    const val AUTO_CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000

    val isConfigured: Boolean
        get() = GITHUB_OWNER.isNotBlank() && GITHUB_REPO.isNotBlank() && !GITHUB_OWNER.startsWith("YOUR_")

    val latestReleaseApiUrl: String
        get() = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
}
