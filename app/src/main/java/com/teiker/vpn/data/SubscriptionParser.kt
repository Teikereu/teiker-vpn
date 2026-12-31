package com.teiker.vpn.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Разобранная подписка: серверы + сообщения панели (например, «Достигнут лимит устройств»). */
data class ParsedSubscription(
    val profiles: List<VpnProfile> = emptyList(),
    val notices: List<String> = emptyList()
)

/**
 * Единая точка разбора ответа подписки:
 *  - Xray JSON (массив полных конфигов Xray — так отвечают панели Happ/v2rayNG-совместимым клиентам);
 *  - base64-список ссылок vless:// / vmess:// / trojan:// / ss://;
 *  - обычный список ссылок.
 */
object SubscriptionParser {

    fun parse(body: String): ParsedSubscription {
        val json = JsonSubscriptionParser.parse(body)
        if (json != null) return json
        val profiles = runCatching { KeyParser.parse(body) }.getOrDefault(emptyList())
        return ParsedSubscription(profiles)
    }
}

/**
 * Разбор Xray JSON-подписки:
 *   [{"remarks":"🇳🇱 Нидерланды","outbounds":[{"protocol":"vless","tag":"proxy",
 *      "settings":{"vnext":[{"address":"…","port":443,"users":[{"id":"…","flow":"…"}]}]},
 *      "streamSettings":{"network":"tcp","security":"reality","realitySettings":{…}}}, …]}]
 *
 * Конфиги-заглушки панели (адрес 0.0.0.0:1) не превращаются в серверы, а их remarks
 * попадают в [ParsedSubscription.notices] — например «App not supported» или «Достигнут лимит устройств».
 */
object JsonSubscriptionParser {

    private val PROXY_PROTOCOLS = setOf("vless", "vmess", "trojan", "shadowsocks")

    fun looksLikeJson(text: String): Boolean {
        val t = text.trimStart()
        return t.startsWith("[") || t.startsWith("{")
    }

    fun parse(text: String): ParsedSubscription? {
        val trimmed = text.trim()
        if (!looksLikeJson(trimmed)) return null

        val configs: List<JSONObject> = runCatching {
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            } else {
                listOf(JSONObject(trimmed))
            }
        }.getOrNull() ?: return null

        val profiles = ArrayList<VpnProfile>()
        val notices = LinkedHashSet<String>()

        configs.forEach { cfg ->
            val remarks = cfg.optString("remarks").trim()
            val outbounds = cfg.optJSONArray("outbounds") ?: JSONArray()
            var profile: VpnProfile? = null
            for (i in 0 until outbounds.length()) {
                val ob = outbounds.optJSONObject(i) ?: continue
                if (ob.optString("protocol").lowercase() !in PROXY_PROTOCOLS) continue
                val p = parseOutbound(ob, remarks)
                if (p != null) {
                    profile = p
                    break
                }
            }
            if (profile != null) {
                // Один ключ = одна конфигурация Xray из подписки целиком, как в Happ/Incy/v2rayNG:
                // сохраняем весь JSON конфига (все аутбауны пула, балансировщик AUTO, observatory,
                // dns, routing), чтобы ядро само выбирало живой сервер из пула, а не первый аутбаунд.
                val params = HashMap(profile.params)
                params["rawConfig"] = cfg.toString()
                profiles.add(profile.copy(params = params))
            } else if (remarks.isNotBlank()) {
                notices.add(remarks)
            }
        }

        return ParsedSubscription(profiles.distinctBy { it.uri }, notices.toList())
    }

    private fun parseOutbound(ob: JSONObject, remarks: String): VpnProfile? {
        val proto = ob.optString("protocol").lowercase()
        val settings = ob.optJSONObject("settings") ?: JSONObject()
        val stream = ob.optJSONObject("streamSettings") ?: JSONObject()

        var host = ""
        var port = 0
        var secret = ""
        var flow = ""
        var method = ""

        when (proto) {
            "vless", "vmess" -> {
                val vnext = settings.optJSONArray("vnext")?.optJSONObject(0) ?: return null
                host = vnext.optString("address")
                port = vnext.optInt("port")
                val user = vnext.optJSONArray("users")?.optJSONObject(0)
                secret = user?.optString("id") ?: ""
                flow = user?.optString("flow") ?: ""
            }
            "trojan" -> {
                val server = settings.optJSONArray("servers")?.optJSONObject(0) ?: return null
                host = server.optString("address")
                port = server.optInt("port")
                secret = server.optString("password")
                if (secret.isEmpty()) {
                    secret = server.optJSONArray("users")?.optJSONObject(0)?.optString("password") ?: ""
                }
            }
            "shadowsocks" -> {
                val server = settings.optJSONArray("servers")?.optJSONObject(0) ?: return null
                host = server.optString("address")
                port = server.optInt("port")
                method = server.optString("method")
                secret = server.optString("password")
            }
        }

        // Заглушки панели: 0.0.0.0:1 и подобные
        if (host.isBlank() || port <= 0) return null
        if (host == "0.0.0.0" && port <= 1) return null
        if (secret.isBlank()) return null

        val network = stream.optString("network", "tcp").ifBlank { "tcp" }
        val security = stream.optString("security", "none").ifBlank { "none" }

        val params = HashMap<String, String>()
        params["type"] = network
        params["security"] = security
        if (flow.isNotBlank()) params["flow"] = flow
        // Исходный аутбаунд Xray из подписки целиком (settings + streamSettings).
        // Xray-ядро собирает конфиг прямо из него — так же, как Happ/Incy/v2rayNG,
        // и ни один параметр панели (path, host, mode, extra, alpn, fp и т.д.) не теряется.
        params["rawOutbound"] = ob.toString()

        var sni = host
        if (security == "reality") {
            stream.optJSONObject("realitySettings")?.let { reality ->
                sni = reality.optString("serverName").ifBlank { host }
                params["pbk"] = reality.optString("publicKey")
                params["sid"] = reality.optString("shortId")
                params["fp"] = reality.optString("fingerprint").ifBlank { "chrome" }
            }
        } else if (security == "tls") {
            stream.optJSONObject("tlsSettings")?.let { tls ->
                sni = tls.optString("serverName").ifBlank { host }
                val fp = tls.optJSONObject("settings")?.optString("fingerprint")?.takeIf { it.isNotBlank() }
                    ?: tls.optString("fingerprint").takeIf { it.isNotBlank() }
                if (fp != null) params["fp"] = fp
            }
        }

        when (network) {
            "ws" -> stream.optJSONObject("wsSettings")?.let { ws ->
                params["path"] = ws.optString("path", "/").ifBlank { "/" }
                val headers = ws.optJSONObject("headers")
                val hostHeader = headers?.optString("Host")?.takeIf { it.isNotBlank() }
                    ?: headers?.optString("host")?.takeIf { it.isNotBlank() }
                if (hostHeader != null) params["host"] = hostHeader
            }
            "grpc" -> stream.optJSONObject("grpcSettings")?.let { grpc ->
                params["serviceName"] = grpc.optString("serviceName")
            }
            "http", "h2" -> stream.optJSONObject("httpSettings")?.let { http ->
                params["path"] = http.optString("path", "/").ifBlank { "/" }
                val hosts = http.optJSONArray("host")
                if (hosts != null && hosts.length() > 0) params["host"] = hosts.optString(0)
            }
            "xhttp", "splithttp" -> {
                val xhttp = stream.optJSONObject("xhttpSettings") ?: stream.optJSONObject("splithttpSettings")
                xhttp?.let {
                    params["path"] = it.optString("path", "/").ifBlank { "/" }
                    it.optString("host").takeIf { h -> h.isNotBlank() }?.let { h -> params["host"] = h }
                    it.optString("mode").takeIf { m -> m.isNotBlank() }?.let { m -> params["mode"] = m }
                    // Исходный объект xhttpSettings целиком (mode, extra, xmux и т.д.):
                    // Xray-ядро использует его как есть, без потери настроек панели.
                    params["xhttpRaw"] = it.toString()
                }
            }
        }

        if (proto == "shadowsocks") {
            params["method"] = method
            params["userinfo"] = "$method:$secret"
        }

        val name = remarks.ifBlank { ob.optString("tag").trim() }.ifBlank { "$host:$port" }

        // Канонический ключ профиля (дедупликация и стабильный id).
        val canonical = buildString {
            append(proto).append('|').append(host).append(':').append(port).append('|').append(secret)
            append('|').append(network).append('/').append(security).append('|').append(sni)
            append('|').append(params["pbk"].orEmpty()).append('|').append(params["sid"].orEmpty())
            append('|').append(params["flow"].orEmpty()).append('|').append(params["path"].orEmpty())
            append('|').append(name)
        }

        val protocol = when (proto) {
            "vless" -> Protocol.VLESS
            "vmess" -> Protocol.VMESS
            "trojan" -> Protocol.TROJAN
            else -> Protocol.SHADOWSOCKS
        }

        return VpnProfile(
            id = UUID.nameUUIDFromBytes(canonical.toByteArray(Charsets.UTF_8)).toString(),
            name = name,
            protocol = protocol,
            uri = canonical,
            host = host,
            port = port,
            transport = network,
            security = security,
            sni = sni,
            secret = secret,
            params = params
        )
    }
}
