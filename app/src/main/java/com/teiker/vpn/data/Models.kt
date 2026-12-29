package com.teiker.vpn.data

/** Протокол ключа, который умеет разбирать приложение. */
enum class Protocol(val title: String) {
    VLESS("VLESS"),
    VMESS("VMess"),
    TROJAN("Trojan"),
    SHADOWSOCKS("Shadowsocks"),
    UNKNOWN("Неизвестно")
}

/**
 * Разобранный ключ подключения.
 * [uri] — исходная строка ключа, [params] — query-параметры из неё (security, sni, pbk, flow, ...).
 */
data class VpnProfile(
    val id: String,
    val name: String,
    val protocol: Protocol,
    val uri: String,
    val host: String = "",
    val port: Int = 0,
    val transport: String = "tcp",
    val security: String = "none",
    val sni: String = "",
    val secret: String = "",
    val params: Map<String, String> = emptyMap()
) {
    val endpoint: String
        get() = if (host.isNotEmpty()) "$host:$port" else "—"
}

/** Режим раздельной маршрутизации (split tunneling). */
enum class RoutingMode(val shortTitle: String, val title: String, val subtitle: String) {
    ALL(
        shortTitle = "Все",
        title = "Все приложения",
        subtitle = "Весь трафик идёт через VPN"
    ),
    ONLY_SELECTED(
        shortTitle = "Выбранные",
        title = "Только выбранные",
        subtitle = "В VPN попадают только отмеченные приложения"
    ),
    ALL_EXCEPT(
        shortTitle = "Кроме",
        title = "Все, кроме выбранных",
        subtitle = "Отмеченные приложения идут мимо VPN"
    )
}
