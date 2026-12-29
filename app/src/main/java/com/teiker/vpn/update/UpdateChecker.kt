package com.teiker.vpn.update

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Запрашивает последний релиз через GitHub API. Вызывать из IO-диспетчера. */
object UpdateChecker {

    fun fetchLatest(): UpdateInfo {
        val json = JSONObject(request(UpdateConfig.latestReleaseApiUrl))
        val tag = json.string("tag_name").ifBlank { throw IOException("В релизе не указан тег версии") }
        val version = normalizeVersion(tag)

        val assets = json.optJSONArray("assets") ?: JSONArray()
        var apkUrl = ""
        var apkSize = 0L
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.string("name")
            if (name.endsWith(UpdateConfig.APK_ASSET_EXTENSION, ignoreCase = true)) {
                apkUrl = asset.string("browser_download_url")
                apkSize = asset.optLong("size")
                break
            }
        }
        if (apkUrl.isBlank()) {
            throw IOException("В последнем релизе ($tag) нет APK-файла")
        }

        return UpdateInfo(
            version = version,
            tag = tag,
            title = json.string("name").ifBlank { tag },
            notes = json.string("body").trim(),
            apkUrl = apkUrl,
            apkSize = apkSize,
            releasePageUrl = json.string("html_url"),
            publishedAt = json.string("published_at")
        )
    }

    private fun request(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "teiker-android")
        }
        try {
            conn.connect()
            val code = conn.responseCode
            when {
                code == 404 -> throw IOException("Релизы ещё не опубликованы")
                code == 403 || code == 429 -> throw IOException("GitHub временно ограничил запросы, попробуйте позже")
                code !in 200..299 -> throw IOException("GitHub ответил HTTP $code")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun JSONObject.string(key: String): String = if (isNull(key)) "" else optString(key)
}
