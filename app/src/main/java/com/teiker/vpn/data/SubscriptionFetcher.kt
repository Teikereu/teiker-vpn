package com.teiker.vpn.data

import android.content.Context
import android.os.Build
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import java.util.UUID

/** Ответ подписки: тело + служебные заголовки панели (название, объявление, трафик, статус HWID). */
data class SubscriptionResponse(
    val body: String,
    val title: String? = null,
    val announce: String? = null,
    val usedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val expireAt: Long = 0L,
    val hwidMaxDevicesReached: Boolean = false,
    val hwidNotSupported: Boolean = false,
    val hwidLimit: Boolean = false
)

/**
 * Загрузка подписки по https-ссылке (вызывать из IO-диспетчера).
 *
 * Панели вроде Remnawave проверяют устройство по заголовкам HWID: без них (или с чужим
 * User-Agent) сервер отдаёт заглушку «App not supported» вместо списка серверов.
 * Поэтому запрос идёт с постоянным для приложения HWID и заголовками устройства,
 * а User-Agent соответствует формату ответа, который умеет разбирать приложение (Xray JSON).
 */
object SubscriptionFetcher {

    private const val PREFS = "teiker_subscription"
    private const val KEY_HWID = "hwid"
    private const val KEY_SUB_URL = "sub_url"
    private const val USER_AGENT = "Happ/2.15.0"

    /** Запоминает ссылку на последнюю загруженную подписку (для кнопки «Обновить подписку»). */
    fun rememberUrl(context: Context, url: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_SUB_URL, url).apply()
    }

    fun lastUrl(context: Context): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SUB_URL, null)?.takeIf { it.isNotBlank() }

    /** Постоянный HWID приложения (генерируется один раз и хранится в SharedPreferences). */
    fun deviceHwid(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_HWID, null)
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString().replace("-", "")
        prefs.edit().putString(KEY_HWID, generated).apply()
        return generated
    }

    fun fetch(context: Context, url: String): SubscriptionResponse {
        val app = context.applicationContext
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "*/*")
            setRequestProperty("x-hwid", deviceHwid(app))
            setRequestProperty("x-device-os", "Android")
            setRequestProperty("x-device-type", "phone")
            setRequestProperty("x-device-model", ascii(Build.MODEL ?: "Android"))
            setRequestProperty("x-ver-os", ascii(Build.VERSION.RELEASE ?: ""))
            setRequestProperty("x-ver-os-sdk", Build.VERSION.SDK_INT.toString())
        }
        try {
            conn.connect()
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val headers = conn.headerFields

            fun header(name: String): String? = headers.entries
                .firstOrNull { it.key != null && it.key.equals(name, ignoreCase = true) }
                ?.value?.firstOrNull()

            val userinfo = header("Subscription-Userinfo") ?: ""
            return SubscriptionResponse(
                body = body,
                title = decodeHeader(header("Profile-Title")),
                announce = decodeHeader(header("Announce")),
                usedBytes = parseUserinfo(userinfo, "upload") + parseUserinfo(userinfo, "download"),
                totalBytes = parseUserinfo(userinfo, "total"),
                expireAt = parseUserinfo(userinfo, "expire") * 1000L,
                hwidMaxDevicesReached = header("x-hwid-max-devices-reached").equals("true", ignoreCase = true),
                hwidNotSupported = header("x-hwid-not-supported").equals("true", ignoreCase = true),
                hwidLimit = header("x-hwid-limit").equals("true", ignoreCase = true)
            )
        } finally {
            conn.disconnect()
        }
    }

    /** Значение заголовка может быть в виде "base64:…" (так делают Happ-совместимые панели). */
    private fun decodeHeader(value: String?): String? {
        if (value.isNullOrBlank()) return null
        val v = value.trim()
        if (!v.startsWith("base64:", ignoreCase = true)) return v
        val encoded = v.substring(7).trim()
        val bytes = runCatching { Base64.getDecoder().decode(encoded) }
            .recoverCatching { Base64.getUrlDecoder().decode(encoded) }
            .getOrNull() ?: return v
        return runCatching { String(bytes, Charsets.UTF_8).trim() }.getOrNull()?.takeIf { it.isNotBlank() } ?: v
    }

    private fun parseUserinfo(header: String, key: String): Long =
        header.split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("$key=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.trim()
            ?.toLongOrNull() ?: 0L

    private fun ascii(value: String): String =
        value.filter { it.code in 32..126 }.ifBlank { "Android" }
}
