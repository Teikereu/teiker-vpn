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
import io.nekohasekai.libbox.TunOptions

/**
 * VPN-сервис teiker на ядре sing-box (libbox 1.14.12).
 *
 * Поток подключения:
 *  1) сервис стартует, сразу вызывает startForeground() (иначе Android 12+ убивает приложение);
 *  2) SingBoxEngine поднимает CommandServer libbox и передаёт ему JSON-конфиг;
 *  3) ядро через PlatformInterface.openTun(TunOptions) просит TUN — сервис собирает
 *     VpnService.Builder из параметров TunOptions (адреса, маршруты, DNS), добавляет
 *     списки приложений для раздельного трафика и вызывает establish();
 *  4) файловый дескриптор TUN возвращается ядру, которое само гоняет через него трафик.
 */
class TeikerVpnService : VpnService() {

    private var engine: TunnelEngine? = null
    @Volatile
    private var running = false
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
        if (running) return

        val store = ProfileStore.get(this)
        val profile = store.activeProfile()

        // ВАЖНО: после startForegroundService() нужно сразу вызвать startForeground().
        // Если сервис остановится (stopSelf) без этого, система принудительно завершит
        // приложение с ForegroundServiceDidNotStartInTimeException — даже если ошибка
        // возникла до начала подключения.
        startForegroundNotification(profile?.name ?: "teiker")

        if (profile == null) {
            fail("Сначала добавьте ключ во вкладке «Ключи»")
            return
        }

        val eng = EngineProvider.get()
        if (!eng.isAvailable()) {
            fail("Ядро туннеля не подключено")
            return
        }

        val mode = store.routingMode.value
        val selected = store.selectedPackages.value.toList()
        includePackages = if (mode == RoutingMode.ONLY_SELECTED) selected else emptyList()
        excludePackages = if (mode == RoutingMode.ALL_EXCEPT) selected else emptyList()

        val started = try {
            eng.start(this, profile, includePackages, excludePackages)
        } catch (t: Throwable) {
            fail("Ошибка запуска ядра: ${t.message ?: t.javaClass.simpleName}")
            return
        }

        if (!started) {
            val detail = eng.lastError
            fail(
                if (detail != null) "Не удалось подключиться: $detail"
                else "Не удалось поднять туннель для ключа «${profile.name}»"
            )
            return
        }

        engine = eng
        running = true
        VpnController.update(
            VpnUiState(
                state = VpnState.CONNECTED,
                message = null,
                profileName = profile.name,
                connectedAt = System.currentTimeMillis()
            )
        )
    }

    /**
     * Вызывается ядром (PlatformInterface.openTun) для создания TUN-интерфейса.
     * Возвращает файловый дескриптор, которым дальше владеет sing-box.
     */
    fun createTun(options: TunOptions?): Int {
        val builder = Builder()
            .setSession("teiker")
            .setMtu(options?.mtu?.takeIf { it > 0 } ?: 1500)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        var hasV4 = false
        runCatching {
            val addrs = options?.inet4Address
            if (addrs != null) {
                while (addrs.hasNext()) {
                    val p = addrs.next()
                    builder.addAddress(p.address(), p.prefix())
                    hasV4 = true
                }
            }
        }
        if (!hasV4) builder.addAddress("172.19.0.1", 30)

        var hasV6 = false
        runCatching {
            val addrs = options?.inet6Address
            if (addrs != null) {
                while (addrs.hasNext()) {
                    val p = addrs.next()
                    builder.addAddress(p.address(), p.prefix())
                    hasV6 = true
                }
            }
        }

        if (options?.autoRoute != false) {
            builder.addRoute("0.0.0.0", 0)
            if (hasV6) builder.addRoute("::", 0)
        }

        // DNS: берём серверы, которые ядро передало в TunOptions; если пусто — 1.1.1.1
        val dns = ArrayList<String>()
        runCatching {
            val servers = options?.dnsServerAddress
            if (servers != null) {
                while (servers.hasNext()) {
                    val s = servers.next()
                    if (!s.isNullOrBlank()) dns.add(s)
                }
            }
        }
        if (dns.isEmpty()) dns.add("1.1.1.1")
        dns.forEach { server -> runCatching { builder.addDnsServer(server) } }

        // Раздельный трафик по приложениям. VpnService.Builder запрещает смешивать
        // addAllowedApplication и addDisallowedApplication (бросает исключение), поэтому режимы
        // взаимоисключающие:
        //  - «только выбранные» — в туннель идут лишь они, остальные (и сам teiker) мимо;
        //  - «все, кроме выбранных» — исключаем выбранные и само приложение.
        if (includePackages.isNotEmpty()) {
            includePackages.forEach { pkg -> runCatching { builder.addAllowedApplication(pkg) } }
        } else {
            excludePackages.forEach { pkg -> runCatching { builder.addDisallowedApplication(pkg) } }
            // Само приложение никогда не заворачиваем в собственный туннель.
            runCatching { builder.addDisallowedApplication(packageName) }
        }

        val pfd = builder.establish() ?: throw IllegalStateException("Android не разрешил создать VPN-интерфейс")
        tunFd = pfd
        return pfd.fd
    }

    /** Закрывает TUN (вызывается ядром при остановке). */
    fun closeTun() {
        val pfd = tunFd
        tunFd = null
        runCatching { pfd?.close() }
    }

    private fun disconnect() {
        if (!running) return
        runCatching { engine?.stop() }
        engine = null
        running = false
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
                description = "Статус активного VPN-подключения teiker"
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
            .setContentTitle("teiker · VPN активен")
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
