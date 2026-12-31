package com.teiker.vpn.vpn

import com.teiker.vpn.data.Protocol
import com.teiker.vpn.data.VpnProfile
import org.json.JSONArray
import org.json.JSONObject

/**
 * Собирает JSON-конфиг sing-box 1.14 (libbox 1.14.12) под выбранный ключ:
 * TUN-инбаунд, DNS, один outbound «proxy» + direct и маршрут по умолчанию через прокси.
 *
 * Особенности формата 1.12+:
 *  - DNS-серверы описаны объектами с полем type: {"type":"udp","tag":"remote","server":"1.1.1.1","detour":"proxy"};
 *  - правила маршрута используют action: "sniff", "hijack-dns";
 *  - домен сервера прокси резолвится через DNS-сервер "local" (domain_resolver), чтобы не было петли;
 *  - в route обязателен default_domain_resolver (в 1.14.0 без него конфиг отклоняется).
 */
object SingBoxConfig {

    fun build(profile: VpnProfile): String {
        val root = JSONObject()
        // level=info: в журнал (карточка «Журнал ядра» на главной) попадают подключения и ошибки
        // исходящих — без этого при «подключено, но не работает» не видно, что происходит.
        root.put("log", JSONObject().put("level", "info").put("timestamp", true))

        root.put(
            "dns",
            JSONObject()
                .put(
                    "servers",
                    JSONArray()
                        .put(
                            JSONObject()
                                .put("type", "https")
                                .put("tag", "remote")
                                .put("server", "1.1.1.1")
                                .put("detour", "proxy")
                        )
                        .put(JSONObject().put("type", "local").put("tag", "local"))
                )
                .put("final", "remote")
        )

        root.put("inbounds", JSONArray().put(tunInbound()))
        root.put(
            "outbounds",
            JSONArray()
                .put(outbound(profile))
                .put(JSONObject().put("type", "direct").put("tag", "direct"))
        )
        root.put(
            "route",
            JSONObject()
                .put("auto_detect_interface", true)
                // sing-box 1.14: без этого поля (или domain_resolver в каждом dial-поле)
                // конфиг отклоняется с FATAL "missing route.default_domain_resolver" и
                // сервис не стартует. Резолвим домены через системный DNS (local).
                .put("default_domain_resolver", "local")
                .put("final", "proxy")
                .put(
                    "rules",
                    JSONArray()
                        .put(JSONObject().put("action", "sniff"))
                        .put(JSONObject().put("protocol", "dns").put("action", "hijack-dns"))
                        .put(JSONObject().put("ip_is_private", true).put("outbound", "direct"))
                )
        )
        return root.toString()
    }

    private fun tunInbound(): JSONObject = JSONObject()
        .put("type", "tun")
        .put("tag", "tun-in")
        .put("interface_name", "tun0")
        .put("address", JSONArray().put("172.19.0.1/30").put("fdfe:dcba:9876::1/126"))
        .put("mtu", 1500)
        .put("auto_route", true)
        .put("strict_route", true)
        .put("stack", "mixed")

    private fun outbound(p: VpnProfile): JSONObject {
        val o = JSONObject()
            .put("tag", "proxy")
            .put("server", p.host)
            .put("server_port", p.port)
        when (p.protocol) {
            Protocol.VLESS -> {
                o.put("type", "vless").put("uuid", p.secret)
                p.params["flow"]?.takeIf { it.isNotBlank() }?.let { o.put("flow", it) }
                o.put("domain_resolver", "local")
                applyTls(o, p)
                applyTransport(o, p)
            }
            Protocol.VMESS -> {
                o.put("type", "vmess")
                    .put("uuid", p.secret)
                    .put("alter_id", p.params["aid"]?.toIntOrNull() ?: 0)
                    .put("security", p.params["scy"] ?: "auto")
                    .put("domain_resolver", "local")
                applyTls(o, p)
                applyTransport(o, p)
            }
            Protocol.TROJAN -> {
                o.put("type", "trojan").put("password", p.secret)
                o.put("domain_resolver", "local")
                applyTls(o, p)
                applyTransport(o, p)
            }
            Protocol.SHADOWSOCKS -> {
                val cred = p.params["userinfo"] ?: p.secret
                o.put("type", "shadowsocks")
                    .put("method", cred.substringBefore(':', "aes-256-gcm"))
                    .put("password", cred.substringAfter(':', ""))
                    .put("domain_resolver", "local")
            }
            Protocol.UNKNOWN -> {
                o.put("type", "direct")
            }
        }
        return o
    }

    private fun applyTls(o: JSONObject, p: VpnProfile) {
        val security = p.security.lowercase()
        if (security != "tls" && security != "reality") return

        val tls = JSONObject()
            .put("enabled", true)
            .put("server_name", p.sni.ifBlank { p.host })
            .put(
                "utls",
                JSONObject()
                    .put("enabled", true)
                    .put("fingerprint", p.params["fp"]?.ifBlank { "chrome" } ?: "chrome")
            )
        if (security == "reality") {
            tls.put(
                "reality",
                JSONObject()
                    .put("enabled", true)
                    .put("public_key", p.params["pbk"] ?: "")
                    .put("short_id", p.params["sid"] ?: "")
            )
        }
        o.put("tls", tls)
    }

    private fun applyTransport(o: JSONObject, p: VpnProfile) {
        when (p.transport.lowercase()) {
            "ws" -> o.put(
                "transport",
                JSONObject()
                    .put("type", "ws")
                    .put("path", p.params["path"] ?: "/")
                    .put(
                        "headers",
                        JSONObject().put("Host", p.params["host"] ?: p.sni.ifBlank { p.host })
                    )
            )
            "grpc" -> o.put(
                "transport",
                JSONObject()
                    .put("type", "grpc")
                    .put("service_name", p.params["serviceName"] ?: p.params["path"] ?: "")
            )
            "http", "h2" -> o.put(
                "transport",
                JSONObject()
                    .put("type", "http")
                    .put("path", p.params["path"] ?: "/")
                    .put("host", JSONArray().put(p.params["host"] ?: p.sni.ifBlank { p.host }))
            )
        }
    }
}
