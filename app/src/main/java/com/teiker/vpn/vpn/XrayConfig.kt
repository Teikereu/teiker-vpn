package com.teiker.vpn.vpn

import com.teiker.vpn.data.Protocol
import com.teiker.vpn.data.VpnProfile
import org.json.JSONArray
import org.json.JSONObject

/**
 * Собирает JSON-конфиг Xray-core под выбранный ключ.
 *
 * Встроенное TUN-ядро Xray (протокол "tun", fd передаётся через StartLoop) принимает
 * пакеты из интерфейса VpnService и гонит TCP/UDP через прокси-аутбаунд. Поддерживаются
 * все транспорты Xray, включая XHTTP (xhttpSettings), которого нет в sing-box.
 *
 * Схема:
 *  - inbound "tun" (sniffing http/tls/quic);
 *  - outbounds: proxy (VLESS/VMess/Trojan/Shadowsocks), direct, block, dns-out;
 *  - routing: DNS (порт 53 из tun) → dns-out, запросы DNS-модуля → proxy,
 *    UDP/443 (QUIC) → block, приватные диапазоны → direct, всё остальное → proxy.
 */
object XrayConfig {

    private const val DNS_TAG = "dns-module"
    private val PRIVATE_CIDRS = listOf(
        "10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "127.0.0.0/8",
        "169.254.0.0/16", "224.0.0.0/4", "fc00::/7", "fe80::/10", "::1/128"
    )

    fun build(profile: VpnProfile, mtu: Int, errorLogPath: String): String {
        val root = JSONObject()

        root.put(
            "log",
            JSONObject()
                .put("loglevel", "info")
                .put("access", "none")
                .put("error", errorLogPath)
        )

        root.put(
            "dns",
            //Такие же DNS, как в подписке панели: обычные 1.1.1.1/1.0.0.1 через прокси
            // (DoH https://1.1.1.1/dns-query через XHTTP давал context deadline exceeded).
            JSONObject()
                .put("tag", DNS_TAG)
                .put("servers", JSONArray().put("1.1.1.1").put("1.0.0.1"))
                .put("queryStrategy", "UseIPv4")
                .put("hosts", JSONObject())
        )

        root.put(
            "inbounds",
            JSONArray().put(
                JSONObject()
                    .put("tag", "tun")
                    .put("protocol", "tun")
                    .put(
                        "settings",
                        JSONObject().put("name", "xray0").put("MTU", mtu)
                    )
                    .put(
                        "sniffing",
                        JSONObject()
                            .put("enabled", true)
                            .put("destOverride", JSONArray().put("http").put("tls").put("quic"))
                    )
            )
        )

        root.put(
            "outbounds",
            JSONArray()
                .put(proxyOutbound(profile))
                .put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
                .put(JSONObject().put("tag", "block").put("protocol", "blackhole"))
                .put(JSONObject().put("tag", "dns-out").put("protocol", "dns"))
        )

        val privateIps = JSONArray()
        PRIVATE_CIDRS.forEach { privateIps.put(it) }

        root.put(
            "routing",
            JSONObject()
                .put("domainStrategy", "AsIs")
                .put(
                    "rules",
                    JSONArray()
                        // DNS-запросы приложений из TUN обслуживает DNS-модуль Xray.
                        .put(rule("dns-out").put("inboundTag", JSONArray().put("tun")).put("port", "53"))
                        // Запросы самого DNS-модуля (DoH на 1.1.1.1) — через прокси.
                        .put(rule("proxy").put("inboundTag", JSONArray().put(DNS_TAG)))
                        // QUIC/HTTP3 блокируем, чтобы браузеры и YouTube шли по TCP.
                        .put(rule("block").put("network", "udp").put("port", "443"))
                        // Локальная сеть — напрямую.
                        .put(rule("direct").put("ip", privateIps))
                        // Всё остальное (tcp и udp) — через прокси.
                        .put(rule("proxy").put("network", "tcp,udp"))
                )
        )

        return root.toString()
    }

    private fun rule(outbound: String): JSONObject =
        JSONObject().put("type", "field").put("outboundTag", outbound)

    private fun proxyOutbound(p: VpnProfile): JSONObject {
        // Сначала пробуем исходный аутбаунд из подписки (как Happ/Incy/v2rayNG):
        // он приходит готовым Xray JSON и содержит все параметры панели без потерь.
        p.params["rawOutbound"]?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { return proxyOutboundFromRaw(raw) }
        }

        // Запасной путь для ключей-ссылок (vless://…): собираем аутбаунд из полей профиля.
        // Xray 26.x: плоский формат settings («address», «port», … прямо в settings);
        // старые settings.vnext / settings.servers удалены и отклоняются ядром.
        val o = JSONObject().put("tag", "proxy")
        when (p.protocol) {
            Protocol.VLESS -> {
                val s = JSONObject()
                    .put("address", p.host)
                    .put("port", p.port)
                    .put("id", p.secret)
                    .put("encryption", "none")
                p.params["flow"]?.takeIf { it.isNotBlank() }?.let { s.put("flow", it) }
                o.put("protocol", "vless").put("settings", s)
            }
            Protocol.VMESS -> {
                val s = JSONObject()
                    .put("address", p.host)
                    .put("port", p.port)
                    .put("id", p.secret)
                    .put("alterId", p.params["aid"]?.toIntOrNull() ?: 0)
                    .put("security", p.params["scy"] ?: "auto")
                o.put("protocol", "vmess").put("settings", s)
            }
            Protocol.TROJAN -> {
                val s = JSONObject()
                    .put("address", p.host)
                    .put("port", p.port)
                    .put("password", p.secret)
                o.put("protocol", "trojan").put("settings", s)
            }
            Protocol.SHADOWSOCKS -> {
                val cred = p.params["userinfo"] ?: p.secret
                val method = p.params["method"]?.takeIf { it.isNotBlank() }
                    ?: cred.substringBefore(':', "aes-256-gcm")
                val password = if (cred.contains(':')) cred.substringAfter(':') else p.secret
                val s = JSONObject()
                    .put("address", p.host)
                    .put("port", p.port)
                    .put("method", method)
                    .put("password", password)
                o.put("protocol", "shadowsocks").put("settings", s)
            }
            Protocol.UNKNOWN -> {
                o.put("protocol", "freedom")
            }
        }
        o.put("streamSettings", streamSettings(p))
        return o
    }

    /**
     * Аутбаунд из подписки «как есть» с переводом старого формата Xray (<26) в новый:
     *  - settings.vnext / settings.servers → плоские поля settings (address, port, id, …);
     *  - streamSettings.network: h2 → http, splithttp → xhttp;
     *  - security: если поле отсутствует, выводим из наличия tlsSettings / realitySettings
     *    (иначе Xray считает VLESS незашифрованным и отклоняет конфиг).
     */
    private fun proxyOutboundFromRaw(raw: String): JSONObject {
        val src = JSONObject(raw)
        val proto = src.optString("protocol").lowercase().ifBlank { "vless" }
        val o = JSONObject()
            .put("tag", "proxy")
            .put("protocol", proto)

        val settingsSrc = src.optJSONObject("settings") ?: JSONObject()
        val flat = JSONObject()
        when (proto) {
            "vless", "vmess" -> {
                val vnext = settingsSrc.optJSONArray("vnext")?.optJSONObject(0)
                if (vnext != null) {
                    flat.put("address", vnext.optString("address"))
                    flat.put("port", vnext.optInt("port"))
                    vnext.optJSONArray("users")?.optJSONObject(0)?.let { user ->
                        val keys = user.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            flat.put(k, user.opt(k))
                        }
                    }
                } else {
                    copyAll(settingsSrc, flat)
                }
            }
            "trojan", "shadowsocks" -> {
                val srv = settingsSrc.optJSONArray("servers")?.optJSONObject(0)
                if (srv != null) {
                    copyAll(srv, flat)
                } else {
                    copyAll(settingsSrc, flat)
                }
            }
            else -> copyAll(settingsSrc, flat)
        }
        o.put("settings", flat)

        val stream = src.optJSONObject("streamSettings")?.let { JSONObject(it.toString()) } ?: JSONObject()
        o.put("streamSettings", normalizeRawStreamSettings(stream, proto, flat))
        return o
    }

    private fun copyAll(from: JSONObject, to: JSONObject) {
        val keys = from.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            to.put(k, from.opt(k))
        }
    }

    private fun normalizeRawStreamSettings(s: JSONObject, proto: String, flatSettings: JSONObject): JSONObject {
        val net = s.optString("network", "tcp").ifBlank { "tcp" }
        s.put(
            "network",
            when (net.lowercase()) {
                "h2" -> "http"
                "splithttp" -> "xhttp"
                else -> net
            }
        )
        var sec = s.optString("security", "").lowercase()
        if (sec.isBlank()) {
            sec = when {
                s.has("realitySettings") -> "reality"
                s.has("tlsSettings") -> "tls"
                else -> ""
            }
        }
        if (sec.isNotBlank()) s.put("security", sec)
        if (proto == "vless" && !flatSettings.has("encryption")) flatSettings.put("encryption", "none")
        return s
    }

    private fun streamSettings(p: VpnProfile): JSONObject {
        val s = JSONObject()
        val network = normalizeNetwork(p.transport)
        s.put("network", network)

        // ВАЖНО: Xray включает TLS/REALITY только по полю security ("tls"/"reality").
        // Одного tlsSettings недостаточно — без security ядро считает VLESS незашифрованным
        // и отклоняет конфиг: «vless without TLS or other encryption is prohibited…».
        when (p.security.lowercase()) {
            "tls" -> {
                s.put("security", "tls")
                s.put("tlsSettings", tlsSettings(p))
            }
            "reality" -> {
                s.put("security", "reality")
                s.put("realitySettings", realitySettings(p))
            }
        }

        when (network) {
            "ws" -> s.put(
                "wsSettings",
                JSONObject()
                    .put("path", p.params["path"]?.takeIf { it.isNotBlank() } ?: "/")
                    .put(
                        "headers",
                        JSONObject().put("Host", headerHost(p))
                    )
            )
            "grpc" -> s.put(
                "grpcSettings",
                JSONObject().put("serviceName", p.params["serviceName"] ?: p.params["path"] ?: "")
            )
            "http" -> s.put(
                "httpSettings",
                JSONObject()
                    .put("path", p.params["path"]?.takeIf { it.isNotBlank() } ?: "/")
                    .put("host", JSONArray().put(headerHost(p)))
            )
            "httpupgrade" -> s.put(
                "httpupgradeSettings",
                JSONObject()
                    .put("path", p.params["path"]?.takeIf { it.isNotBlank() } ?: "/")
                    .put("host", headerHost(p))
            )
            "xhttp" -> s.put("xhttpSettings", xhttpSettings(p))
        }
        return s
    }

    private fun normalizeNetwork(t: String): String = when (t.lowercase().ifBlank { "tcp" }) {
        "h2" -> "http"
        "splithttp" -> "xhttp"
        else -> t.lowercase().ifBlank { "tcp" }
    }

    private fun headerHost(p: VpnProfile): String =
        p.params["host"]?.takeIf { it.isNotBlank() } ?: p.sni.ifBlank { p.host }

    private fun tlsSettings(p: VpnProfile): JSONObject = JSONObject()
        .put("serverName", p.sni.ifBlank { p.host })
        .put("fingerprint", p.params["fp"]?.takeIf { it.isNotBlank() } ?: "chrome")
        .put("allowInsecure", false)

    private fun realitySettings(p: VpnProfile): JSONObject = JSONObject()
        .put("serverName", p.sni.ifBlank { p.host })
        .put("fingerprint", p.params["fp"]?.takeIf { it.isNotBlank() } ?: "chrome")
        .put("publicKey", p.params["pbk"] ?: "")
        .put("shortId", p.params["sid"] ?: "")
        .put("spiderX", p.params["spx"] ?: "/")
        .put("show", false)

    /**
     * XHTTP (он же splithttp). Если подписка дала исходный объект xhttpSettings
     * (mode, extra, xmux и т.д.) — используем его целиком; иначе собираем из параметров ключа.
     */
    private fun xhttpSettings(p: VpnProfile): JSONObject {
        p.params["xhttpRaw"]?.let { raw ->
            runCatching { return JSONObject(raw) }
        }
        val xs = JSONObject()
        xs.put("path", p.params["path"]?.takeIf { it.isNotBlank() } ?: "/")
        val host = headerHost(p)
        if (host.isNotBlank()) xs.put("host", host)
        p.params["mode"]?.takeIf { it.isNotBlank() }?.let { xs.put("mode", it) }
        p.params["extra"]?.takeIf { it.isNotBlank() }?.let { extra ->
            runCatching { xs.put("extra", JSONObject(extra)) }
        }
        return xs
    }
}
