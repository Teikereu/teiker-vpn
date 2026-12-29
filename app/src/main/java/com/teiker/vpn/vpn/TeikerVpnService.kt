package com.teiker.vpn.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import androidx.core.app.NotificationCompat
import com.teiker.vpn.MainActivity
import com.teiker.vpn.R
import com.teiker.vpn.data.ProfileStore
import com.teiker.vpn.data.RoutingMode

/**
 * VPN-сервис teiker.
 *
 * Здесь собирается VpnService.Builder: адреса, маршрут по умолчанию, DNS и — главное —
 * списки приложений для раздельной маршрутизации:
 *   ONLY_SELECTED → builder.addAllowedApplication(pkg)   (в VPN идут только отмеченные)
 *   ALL_EXCEPT    → builder.addDisallowedApplication(pkg) (отмеченные идут мимо VPN)
 *   ALL           → списки не задаются (в VPN идут все)
 *
 * Готовый Builder передаётся ядру туннеля (TunnelEngine), которое вызывает builder.establish().
 */
class TeikerVpnService : VpnService() {

    private var engine: TunnelEngine? = null
    @Volatile
    private var running = false
    private var foregroundStarted = false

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
        // возникла до начала подключения (например, ядро туннеля не подключено).
        startForegroundNotification(profile?.name ?: "teiker")

        if (profile == null) {
            fail("Сначала добавьте ключ во вкладке «Ключи»")
            return
        }

        val eng = EngineProvider.get()
        if (!eng.isAvailable()) {
            fail("Ядро туннеля не подключено. Добавьте libbox.aar — см. README, раздел «Ядро туннеля»")
            return
        }

        val builder = Builder()
            .setSession("teiker")
            .setMtu(1500)
            .addAddress("10.10.0.2", 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("1.1.1.1")
            .addDnsServer("8.8.8.8")
            .setBlocking(false)

        applySplitTunneling(builder, store)

        // Само приложение никогда не заворачиваем в собственный туннель.
        runCatching { builder.addDisallowedApplication(packageName) }

        val started = try {
            eng.start(builder, profile) { fd -> protect(fd) }
        } catch (t: Throwable) {
            fail("Ошибка запуска ядра: ${t.message ?: t.javaClass.simpleName}")
            return
        }

        if (!started) {
            fail("Не удалось поднять туннель для ключа «${profile.name}»")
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

    private fun applySplitTunneling(builder: Builder, store: ProfileStore) {
        val mode = store.routingMode.value
        val packages = store.selectedPackages.value
        when (mode) {
            RoutingMode.ALL -> Unit
            RoutingMode.ONLY_SELECTED -> packages.forEach { pkg ->
                runCatching { builder.addAllowedApplication(pkg) }
            }
            RoutingMode.ALL_EXCEPT -> packages.forEach { pkg ->
                runCatching { builder.addDisallowedApplication(pkg) }
            }
        }
    }

    private fun disconnect() {
        if (!running) return
        runCatching { engine?.stop() }
        engine = null
        running = false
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
