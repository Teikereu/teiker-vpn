package com.teiker.vpn.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.system.OsConstants
import android.util.Log
import com.teiker.vpn.BuildConfig
import com.teiker.vpn.data.VpnProfile
import go.Seq
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import libv2ray.ProcessFinder
import java.net.InetSocketAddress
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ядро туннеля на Xray-core (AndroidLibXrayLite, пакет libv2ray).
 *
 * Почему Xray, а не sing-box: ядро sing-box не поддерживает транспорт XHTTP
 * (`unknown transport type: xhttp`), а подписки панелей вроде Remnawave/5G VPN
 * отдают ключи VLESS с network=xhttp. Xray-core умеет XHTTP, REALITY, WS, gRPC,
 * HTTP/2, HTTPUpgrade, VMess, Trojan и Shadowsocks.
 *
 * Поток: сервис создаёт TUN через VpnService.Builder → XrayEngine передаёт fd ядру
 * через CoreController.startLoop(config, tunFd) (Xray читает его из xray.tun.fd) →
 * TUN-inbound ядра гоняет трафик через прокси-аутбаунд.
 */
object XrayEngine : TunnelEngine {

    private const val TAG = "XrayEngine"
    private const val PREFS = "teiker_xray"
    private const val KEY_XUDP = "xudp_key"
    private const val MTU = 1500

    @Volatile
    private var controller: CoreController? = null

    @Volatile
    private var service: TeikerVpnService? = null

    private val initDone = AtomicBoolean(false)

    @Volatile
    override var lastError: String? = null
        private set

    override fun isAvailable(): Boolean = true

    override fun start(
        service: VpnService,
        profile: VpnProfile,
        includePackages: List<String>,
        excludePackages: List<String>
    ): Boolean {
        stop()
        lastError = null

        val svc = service as? TeikerVpnService
        if (svc == null) {
            lastError = "VPN-сервис недоступен"
            return false
        }
        this.service = svc
        svc.includePackages = includePackages
        svc.excludePackages = excludePackages

        return try {
            ensureInit(svc)
            EngineLog.startSession(
                svc,
                "===== TeikerVPN ${BuildConfig.VERSION_NAME}: запуск Xray (${runCatching { Libv2ray.checkVersionX() }.getOrDefault("?")}), " +
                    "ключ «${profile.name}» (${profile.protocol} ${profile.host}:${profile.port}, ${profile.transport}/${profile.security}) ====="
            )
            val configSource = when {
                !profile.params["rawConfig"].isNullOrBlank() ->
                    "конфиг подписки целиком (как Happ/Incy/v2rayNG): пул аутбаунов, балансировщик, DNS и маршруты панели"
                !profile.params["rawOutbound"].isNullOrBlank() ->
                    "аутбаунд из подписки (как есть)"
                else ->
                    "собран из полей ключа (${profile.transport}, path=${profile.params["path"].orEmpty().ifBlank { "-" }}, host=${profile.params["host"].orEmpty().ifBlank { "-" }})"
            }
            EngineLog.append(svc, "конфиг: $configSource")
            logOutboundSummary(svc, profile)
            val config = XrayConfig.build(profile, MTU, svc.xrayErrorLogPath())
            val pfd = svc.createTun()
            val c = Libv2ray.newCoreController(Callback(svc))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { c.registerProcessFinder(ProcessFinderImpl(svc)) }
            }
            controller = c
            c.startLoop(config, pfd.fd)
            // Самопроверка: измеряем задержку до google через поднятый туннель.
            // Пишем результат в журнал — сразу видно, работает ли прокси или нет.
            Thread({
                try {
                    val ms = c.measureDelay("https://www.google.com/generate_204", 8L)
                    EngineLog.append(svc, "проверка через туннель: $ms мс")
                } catch (t: Throwable) {
                    EngineLog.append(svc, "проверка через туннель не удалась: ${t.message ?: t.javaClass.simpleName}")
                }
            }, "teiker-selftest").apply { isDaemon = true }.start()
            true
        } catch (t: Throwable) {
            Log.e(TAG, "start failed", t)
            lastError = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
            EngineLog.append(svc, "ошибка запуска ядра Xray: ${t.javaClass.simpleName}: ${t.message}")
            stop()
            false
        }
    }

    override fun stop() {
        val c = controller
        controller = null
        if (c != null) {
            runCatching { c.stopLoop() }
        }
        val svc = service
        service = null
        svc?.closeTun()
    }

    /** Короткая сводка параметров прокси-аутбаунда для журнала (без секретов). */
    private fun logOutboundSummary(context: Context, profile: VpnProfile) {
        runCatching {
            val cfg = profile.params["rawConfig"]
            if (!cfg.isNullOrBlank()) {
                val root = org.json.JSONObject(cfg)
                val obs = root.optJSONArray("outbounds") ?: org.json.JSONArray()
                val tags = ArrayList<String>()
                for (i in 0 until obs.length()) {
                    val ob = obs.optJSONObject(i) ?: continue
                    tags.add("${ob.optString("tag", "?")}:${ob.optString("protocol", "?")}")
                }
                val bal = root.optJSONObject("routing")?.optJSONArray("balancers")
                val balTags = ArrayList<String>()
                if (bal != null) for (i in 0 until bal.length()) {
                    bal.optJSONObject(i)?.optString("tag")?.takeIf { it.isNotBlank() }?.let { balTags.add(it) }
                }
                val alive = ArrayList<String>()
                if (root.has("observatory")) alive.add("observatory")
                if (root.has("burstObservatory")) alive.add("burstObservatory")
                EngineLog.append(
                    context,
                    "конфиг подписки: аутбауны [${tags.joinToString(", ")}]" +
                        (if (balTags.isEmpty()) "" else ", балансировщик [${balTags.joinToString(", ")}]") +
                        (if (alive.isEmpty()) "" else ", ${alive.joinToString("/")}")
                )
            }
            val raw = profile.params["rawOutbound"]
            if (raw.isNullOrBlank()) {
                EngineLog.append(
                    context,
                    "аутбаунд: ${profile.protocol} ${profile.transport}/${profile.security} " +
                        "path=${profile.params["path"].orEmpty().ifBlank { "-" }} host=${profile.params["host"].orEmpty().ifBlank { "-" }}"
                )
                return
            }
            val ob = org.json.JSONObject(raw)
            val ss = ob.optJSONObject("streamSettings")
            val xs = ss?.optJSONObject("xhttpSettings") ?: ss?.optJSONObject("splithttpSettings")
            val ts = ss?.optJSONObject("tlsSettings")
            val rs = ss?.optJSONObject("realitySettings")
            EngineLog.append(
                context,
                "аутбаунд: ${ob.optString("protocol")} network=${ss?.optString("network") ?: "-"} " +
                    "security=${ss?.optString("security") ?: "-"} sni=${ts?.optString("serverName") ?: rs?.optString("serverName") ?: "-"} " +
                    "path=${xs?.optString("path") ?: "-"} host=${xs?.optString("host") ?: "-"} mode=${xs?.optString("mode") ?: "-"} " +
                    "alpn=${ts?.optJSONArray("alpn")?.toString() ?: "-"}"
            )
        }
    }

    private fun ensureInit(app: Context) {
        if (initDone.get()) return
        synchronized(this) {
            if (initDone.get()) return
            val appCtx = app.applicationContext
            runCatching { Seq.setContext(appCtx) }
            val assetDir = runCatching { appCtx.getDir("xray-assets", Context.MODE_PRIVATE).absolutePath }.getOrDefault("")
            val prefs = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            var key = prefs.getString(KEY_XUDP, null)?.trim()
            if (!isValidXudpKey(key)) {
                // Xray ждёт строго base64url без паддинга от ровно 32 байт (base64.RawURLEncoding):
                // 43 символа из [A-Za-z0-9_-]. Прежние версии сохраняли hex (1.0.9–1.0.10) или
                // ключ с переводом строки от android.util.Base64 (1.0.11–1.0.12 — Go-декодер
                // на устройстве видел от него только 30 байт: «len 30»).
                key = newXudpKey()
                prefs.edit().putString(KEY_XUDP, key).apply()
            }
            EngineLog.append(appCtx, "XUDP-ключ: ${key!!.length} симв. (строгий base64url)")
            Libv2ray.initCoreEnv(assetDir, key)
            initDone.set(true)
        }
    }

    private val XUDP_KEY_PATTERN = Regex("^[A-Za-z0-9_-]{43}$")

    /**
     * Ключ XUDP: ровно 32 случайных байта в base64url без паддинга и без каких-либо переносов
     * строки. Используем java.util.Base64 (API 26+): в отличие от android.util.Base64 он
     * никогда не добавляет '\n' в конец строки.
     */
    private fun newXudpKey(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun isValidXudpKey(key: String?): Boolean {
        if (key == null || !XUDP_KEY_PATTERN.matches(key)) return false
        return runCatching {
            Base64.getUrlDecoder().decode(key).size == 32
        }.getOrDefault(false)
    }

    /** Колбэки жизненного цикла ядра. */
    private class Callback(private val context: Context) : CoreCallbackHandler {
        override fun startup(): Long {
            EngineLog.append(context, "Xray: ядро запущено")
            return 0L
        }

        override fun shutdown(): Long {
            EngineLog.append(context, "Xray: ядро остановлено")
            return 0L
        }

        override fun onEmitStatus(level: Long, message: String?): Long {
            if (!message.isNullOrBlank()) EngineLog.append(context, "Xray: $message")
            return 0L
        }
    }

    /** Определение UID приложения-владельца соединения (для правил по процессам). */
    private class ProcessFinderImpl(context: Context) : ProcessFinder {
        private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

        override fun findProcessByConnection(
            network: String,
            srcIP: String,
            srcPort: Long,
            destIP: String,
            destPort: Long
        ): Long {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return -1L
            val manager = cm ?: return -1L
            val proto = when (network.lowercase()) {
                "tcp" -> OsConstants.IPPROTO_TCP
                "udp" -> OsConstants.IPPROTO_UDP
                else -> return -1L
            }
            return try {
                val uid = manager.getConnectionOwnerUid(
                    proto,
                    InetSocketAddress(srcIP, srcPort.toInt()),
                    InetSocketAddress(destIP, destPort.toInt())
                )
                if (uid < 0) -1L else uid.toLong()
            } catch (t: Throwable) {
                -1L
            }
        }
    }
}
