package com.teiker.vpn.data

import android.net.Uri
import org.json.JSONObject
import java.net.URLDecoder
import java.util.Base64
import java.util.UUID

/**
 * Разбирает ключи подключения в формате share-ссылок:
 *  - vless://uuid@host:port?security=reality&pbk=...&sni=...&type=tcp#name
 *  - trojan://password@host:port?...#name
 *  - ss://base64(method:password)@host:port#name
 *  - vmess://base64(json)
 *  - base64-подписка (список ссылок, по одной в строке)
 */
object KeyParser {

    fun parse(input: String): List<VpnProfile> {
        val raw = input.trim()
        if (raw.isEmpty()) return emptyList()

        var lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }

        // Одна «голая» строка без схемы — возможно, это base64-подписка целиком.
        if (lines.size == 1 && !lines[0].contains("://")) {
            val decoded = decodeBase64(lines[0])
            if (decoded != null && decoded.contains("://")) {
                lines = decoded.lines().map { it.trim() }.filter { it.isNotEmpty() }
            }
        }

        return lines.mapNotNull { parseLine(it) }.distinctBy { it.uri }
    }

    fun parseLine(line: String): VpnProfile? = when {
        line.startsWith("vless://", ignoreCase = true) -> parseStandard(line, Protocol.VLESS)
        line.startsWith("trojan://", ignoreCase = true) -> parseStandard(line, Protocol.TROJAN)
        line.startsWith("ss://", ignoreCase = true) -> parseShadowsocks(line)
        line.startsWith("vmess://", ignoreCase = true) -> parseVmess(line)
        else -> null
    }

    private fun parseStandard(line: String, protocol: Protocol): VpnProfile? {
        val uri = runCatching { Uri.parse(line) }.getOrNull()
        val hostPort = extractHostPort(line, uri) ?: return null
        val (host, port) = hostPort

        val params = HashMap<String, String>()
        uri?.let { u ->
            u.queryParameterNames?.forEach { key ->
                u.getQueryParameter(key)?.let { params[key] = it }
            }
        }

        val name = uri?.fragment?.let { safeDecode(it) }?.takeIf { it.isNotBlank() } ?: "$host:$port"
        val secret = uri?.userInfo?.let { safeDecode(it) } ?: ""

        return VpnProfile(
            id = stableId(line),
            name = name,
            protocol = protocol,
            uri = line,
            host = host,
            port = port,
            transport = params["type"] ?: params["net"] ?: "tcp",
            security = params["security"] ?: "none",
            sni = params["sni"] ?: params["peer"] ?: host,
            secret = secret,
            params = params
        )
    }

    private fun parseVmess(line: String): VpnProfile? {
        val body = line.removePrefix("vmess://").substringBefore('#').trim()
        val json = decodeBase64(body) ?: return null
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return null

        val host = obj.optString("add").takeIf { it.isNotBlank() } ?: return null
        val port = obj.optString("port").toIntOrNull() ?: 443
        val name = obj.optString("ps").takeIf { it.isNotBlank() } ?: "$host:$port"

        val params = HashMap<String, String>()
        params["net"] = obj.optString("net", "tcp").ifBlank { "tcp" }
        params["security"] = obj.optString("tls", "none").ifBlank { "none" }
        params["sni"] = obj.optString("sni").ifBlank { obj.optString("host") }
        params["path"] = obj.optString("path")
        params["host"] = obj.optString("host")
        params["scy"] = obj.optString("scy", "auto").ifBlank { "auto" }
        params["aid"] = obj.optString("aid", "0").ifBlank { "0" }

        return VpnProfile(
            id = stableId(line),
            name = name,
            protocol = Protocol.VMESS,
            uri = line,
            host = host,
            port = port,
            transport = params.getValue("net"),
            security = params.getValue("security"),
            sni = params.getValue("sni").ifBlank { host },
            secret = obj.optString("id"),
            params = params
        )
    }

    private fun parseShadowsocks(line: String): VpnProfile? {
        val body = line.removePrefix("ss://")
        val main = body.substringBefore('#')
        val fragment = body.substringAfter('#', "")

        val at = main.lastIndexOf('@')
        if (at <= 0) return null
        val userInfo = main.substring(0, at)
        val hostPart = main.substring(at + 1).substringBefore('?').substringBefore('/')
        val hostPort = splitHostPort(hostPart) ?: return null
        val (host, port) = hostPort

        val decodedUser = decodeBase64(userInfo)?.takeIf { it.contains(':') } ?: userInfo
        val name = safeDecode(fragment).takeIf { it.isNotBlank() } ?: "$host:$port"

        val params = HashMap<String, String>()
        params["userinfo"] = decodedUser

        return VpnProfile(
            id = stableId(line),
            name = name,
            protocol = Protocol.SHADOWSOCKS,
            uri = line,
            host = host,
            port = port,
            transport = "tcp",
            security = "none",
            sni = host,
            secret = decodedUser,
            params = params
        )
    }

    /** Достаёт host и port из authority share-ссылки; Uri может не распарсить экзотические хосты. */
    private fun extractHostPort(line: String, uri: Uri?): Pair<String, Int>? {
        val uHost = uri?.host
        val uPort = uri?.port ?: -1
        if (!uHost.isNullOrBlank() && uPort > 0) return uHost to uPort

        val afterScheme = line.substringAfter("://", "")
        val authority = afterScheme
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('@')
        return splitHostPort(authority)
    }

    private fun splitHostPort(value: String): Pair<String, Int>? {
        val v = value.trim()
        if (v.isEmpty()) return null
        // IPv6 в квадратных скобках: [2001:db8::1]:443
        if (v.startsWith("[")) {
            val close = v.indexOf(']')
            if (close <= 1) return null
            val host = v.substring(1, close)
            val port = v.substring(close + 1).removePrefix(":").toIntOrNull() ?: 443
            return host to port
        }
        val host = v.substringBeforeLast(':')
        val port = v.substringAfterLast(':').toIntOrNull() ?: 443
        return host.takeIf { it.isNotBlank() }?.let { it to port }
    }

    private fun safeDecode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    private fun decodeBase64(text: String): String? {
        val cleaned = text.trim()
            .replace("\n", "")
            .replace("\r", "")
            .replace(" ", "")
            .replace("\t", "")
        if (cleaned.isEmpty()) return null
        val padded = cleaned + "=".repeat((4 - cleaned.length % 4) % 4)
        val bytes = runCatching { Base64.getUrlDecoder().decode(padded) }
            .recoverCatching { Base64.getDecoder().decode(padded) }
            .getOrNull() ?: return null
        return runCatching { String(bytes, Charsets.UTF_8) }.getOrNull()
    }

    private fun stableId(uri: String): String =
        UUID.nameUUIDFromBytes(uri.toByteArray(Charsets.UTF_8)).toString()
}
