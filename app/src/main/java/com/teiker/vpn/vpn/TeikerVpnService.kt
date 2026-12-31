package com.teiker.vpn.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.teiker.vpn.MainActivity
import com.teiker.vpn.R
import com.teiker.vpn.data.ProfileStore
import com.teiker.vpn.data.RoutingMode
import com.teiker.vpn.data.SubscriptionFetcher
import com.teiker.vpn.data.SubscriptionParser
import com.teiker.vpn.data.VpnProfile

/**
 * VPN-сервис teiker на ядре Xray-core (libv2ray / AndroidLibXrayLite).
 *
 * Поток подключения:
 *  1) сервис стартует, сразу вызывает startForeground() (иначе Android 12+ убивает приложение);
 *  2) в фоне сервис создаёт TUN через VpnService.Builder (createTun) и передаёт его fd
 *     ядру Xray: CoreController.startLoop(конфиг, fd) — Xray читает fd из xray.tun.fd;
 *  3) TUN-inbound ядра гоняет пакеты через прокси-аутбаунд (VLESS/XHTTP, REALITY, WS, gRPC,
 *     HTTP/2, VMess, Trojan, Shadowsocks).
 */
class TeikerVpnService : VpnService() {

    private var engine: TunnelEngine? = null
    @Volatile
    private var running = false
    @Volatile
    private var starting = false
    private var foregroundStarted = false
    @Volatile
    private var tunFd: ParcelFileDescriptor? = null

    // Списки для раздельного трафика, заполняются перед запуском ядра.
    @Volatile
    var includePackages: List<String> = emptyList()
    @Volatile
    var excludePackages: List<String> = emptyList()

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CONNECT -> connect()
            ACTION_DISCONNECT -> {
                disconnect()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun connect() {
        if (running || starting) return
        starting = true

        val store = ProfileStore.get(this)
        val profile = store.activeProfile()

        // ВАЖНО: после startForegroundService() нужно сразу вызвать startForeground().
        startForegroundNotification(profile?.name ?: "TeikerVPN")

        if (profile == null) {
            starting = false
            fail("Сначала добавьте ключ во вкладке «Ключи»")
            return
        }

        val eng = EngineProvider.get()
        if (!eng.isAvailable()) {
            starting = false
            fail("Ядро туннеля не подключено")
            return
        }

        val mode = store.routingMode.value
        val selected = store.selectedPackages.value.toList()
        includePackages = if (mode == RoutingMode.ONLY_SELECTED) selected else emptyList()
        excludePackages = if (mode == RoutingMode.ALL_EXCEPT) selected else emptyList()

        // Поднятие туннеля и старт Xray — в фоновом потоке, чтобы не блокировать main.
        Thread({
            val useProfile = refreshProfileFromSubscriptionIfNeeded(profile)
            val started = try {
                eng.start(this, useProfile, includePackages, excludePackages)
            } catch (t: Throwable) {
                EngineLog.append(this, "ошибка запуска: ${t.javaClass.simpleName}: ${t.message}")
                starting = false
                runOnService { fail("Ошибка запуска ядра: ${t.message ?: t.javaClass.simpleName}") }
                return@Thread
            }

            if (started) {
                engine = eng
                running = true
                starting = false
                VpnController.update(
                    VpnUiState(
                        state = VpnState.CONNECTED,
                        message = null,
                        profileName = profile.name,
                        connectedAt = System.currentTimeMillis()
                    )
                )
            } else {
                starting = false
                val detail = eng.lastError
                runOnService {
                    fail(
                        if (detail != null) "Не удалось подключиться: $detail"
                        else "Не удалось поднять туннель для ключа «${profile.name}»"
                    )
                }
            }
        }, "teiker-connect").start()
    }

    private fun runOnService(block: () -> Unit) {
        android.os.Handler(mainLooper).post(block)
    }

    /**
     * Если выбранный ключ из подписки сохранён старой версией без полного конфига подписки
     * (rawConfig — все аутбауны пула, балансировщик AUTO, observatory), тихо перезагружаем
     * подписку и подхватываем его. Так же обновляем ключи с одним rawOutbound из 1.0.12–1.0.14.
     * Ошибка обновления не мешает подключению — пробуем как есть.
     */
    private fun refreshProfileFromSubscriptionIfNeeded(profile: VpnProfile): VpnProfile {
        if (!profile.params["rawConfig"].isNullOrBlank()) return profile
        val url = SubscriptionFetcher.lastUrl(this) ?: return profile
        return try {
            val resp = SubscriptionFetcher.fetch(this, url)
            val parsed = SubscriptionParser.parse(resp.body)
            if (parsed.profiles.isEmpty()) {
                val why = parsed.notices.joinToString("; ").ifBlank {
                    if (resp.hwidMaxDevicesReached) "достигнут лимит устройств" else "пустой ответ"
                }
                EngineLog.append(this, "обновление подписки: серверов нет ($why)")
                return profile
            }
            val store = ProfileStore.get(this)
            store.mergeProfiles(parsed.profiles)
            EngineLog.append(this, "обновление подписки: получено серверов ${parsed.profiles.size}")
            val updated = store.activeProfile()
            if (updated != null && updated.id == profile.id && !updated.params["rawConfig"].isNullOrBlank()) {
                return updated
            }
            // Активный профиль мог быть создан из другого аутбаунда той же конфигурации —
            // ищем свежий профиль с тем же названием ключа и переключаемся на него.
            val byName = store.profiles.value.firstOrNull {
                it.name == profile.name && !it.params["rawConfig"].isNullOrBlank()
            }
            if (byName != null) {
                store.selectProfile(byName.id)
                return byName
            }
            profile
        } catch (t: Throwable) {
            EngineLog.append(this, "обновление подписки не удалось: ${t.message ?: t.javaClass.simpleName}")
            profile
        }
    }

    /** Абсолютный путь к файлу ошибок Xray (поле log.error конфига). */
    fun xrayErrorLogPath(): String = EngineLog.xrayErrorFile(this).absolutePath

    /**
     * Создаёт TUN-интерфейс для ядра Xray и возвращает дескриптор (владелец — сервис).
     */
    fun createTun(): ParcelFileDescriptor {
        val builder = Builder()
            .setSession("TeikerVPN")
            .setMtu(1500)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        builder.addAddress("172.19.0.1", 30)
        builder.addAddress("fdfe:dcba:9876::1", 126)
        builder.addRoute("0.0.0.0", 0)
        builder.addRoute("::", 0)

        // DNS-запросы приложений уходят в TUN и перехватываются DNS-модулем Xray.
        runCatching { builder.addDnsServer("1.1.1.1") }

        // Раздельный трафик по приложениям. VpnService.Builder запрещает смешивать
        // addAllowedApplication и addDisallowedApplication (бросает исключение), поэтому режимы
        // взаимоисключающие:
        //  - «только выбранные» — в туннель идут лишь они, остальные (и сам teiker) мимо;
        //  - «все, кроме выбранных» — исключаем выбранные и само приложение.
        if (includePackages.isNotEmpty()) {
            includePackages.forEach { pkg -> runCatching { builder.addAllowedApplication(pkg) } }
        } else {
            excludePackages.forEach { pkg -> runCatching { builder.addDisallowedApplication(pkg) } }
            // Само приложение никогда не заворачиваем в собственный туннель:
            // сокеты ядра Xray должны выходить в интернет напрямую.
            runCatching { builder.addDisallowedApplication(packageName) }
        }

        val pfd = builder.establish() ?: throw IllegalStateException("Android не разрешил создать VPN-интерфейс")
        tunFd = pfd
        return pfd
    }

    /** Закрывает TUN (вызывается при остановке). */
    fun closeTun() {
        val pfd = tunFd
        tunFd = null
        runCatching { pfd?.close() }
    }

    private fun disconnect() {
        if (!running && !starting) return
        starting = false
        if (running) {
            runCatching { engine?.stop() }
            engine = null
            running = false
        }
        closeTun()
        stopForegroundCompat()
        VpnController.update(VpnUiState())
    }

    private fun fail(message: String) {
        stopForegroundCompat()
        VpnController.update(VpnUiState(state = VpnState.ERROR, message = message))
        stopSelf()
    }

    override fun onRevoke() {
        disconnect()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        if (running) {
            runCatching { engine?.stop() }
            engine = null
            running = false
            closeTun()
            VpnController.update(VpnUiState())
        }
        super.onDestroy()
    }

    // ---------- Уведомление ----------

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "VPN-подключение",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Статус активного VPN-подключения TeikerVPN"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun startForegroundNotification(profileName: String) {
        val notification = buildNotification(profileName)
        val withType = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.isSuccess
        if (!withType) {
            // На некоторых прошивках тип specialUse может быть запрещён — пробуем без типа.
            runCatching { startForeground(NOTIFICATION_ID, notification) }
        }
        foregroundStarted = true
    }

    private fun buildNotification(profileName: String): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            flags
        )

        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, TeikerVpnService::class.java).setAction(ACTION_DISCONNECT),
            flags
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentTitle("TeikerVPN · защищено")
            .setContentText(profileName)
            .setOngoing(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentIntent)
            .addAction(0, "Отключить", disconnectIntent)
            .build()
    }

    private fun stopForegroundCompat() {
        if (!foregroundStarted) return
        foregroundStarted = false
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
    }

    companion object {
        const val ACTION_CONNECT = "com.teiker.vpn.action.CONNECT"
        const val ACTION_DISCONNECT = "com.teiker.vpn.action.DISCONNECT"
        private const val CHANNEL_ID = "teiker_vpn"
        private const val NOTIFICATION_ID = 1001
    }
}
