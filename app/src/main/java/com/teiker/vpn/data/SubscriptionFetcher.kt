package com.teiker.vpn.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Загружает текст подписки по https-ссылке (вызывать из IO-диспетчера). */
object SubscriptionFetcher {

    fun fetch(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "teiker/1.0")
            setRequestProperty("Accept", "*/*")
        }
        try {
            connection.connect()
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
