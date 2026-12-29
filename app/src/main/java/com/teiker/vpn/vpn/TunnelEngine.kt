package com.teiker.vpn.vpn

import android.net.VpnService
import com.teiker.vpn.data.VpnProfile

/**
 * Ядро туннеля. Реализация получает уже настроенный Builder (адреса, маршруты, split-tunneling
 * по приложениям), сама создаёт TUN через builder.establish() и поднимает прокси-протокол.
 */
interface TunnelEngine {
    /** true, если ядро реально присутствует и может поднять туннель. */
    fun isAvailable(): Boolean

    /**
     * Запускает туннель. [protect] нужно вызывать для всех сокетов ядра, идущих в сторону сервера,
     * чтобы не уйти в собственный TUN (петля маршрутизации).
     * @return true, если туннель запущен.
     */
    fun start(builder: VpnService.Builder, profile: VpnProfile, protect: (Int) -> Boolean): Boolean

    /** Останавливает туннель и освобождает ресурсы. */
    fun stop()
}

/** Заглушка: ядро не подключено. Сервис покажет пользователю понятное сообщение. */
object DemoEngine : TunnelEngine {
    override fun isAvailable(): Boolean = false
    override fun start(builder: VpnService.Builder, profile: VpnProfile, protect: (Int) -> Boolean): Boolean = false
    override fun stop() = Unit
}

/** Выбирает доступное ядро один раз на процесс. */
object EngineProvider {
    @Volatile
    private var cached: TunnelEngine? = null

    fun get(): TunnelEngine = cached ?: create().also { cached = it }

    private fun create(): TunnelEngine {
        if (SingBoxEngine.isAvailable()) return SingBoxEngine
        return DemoEngine
    }
}
