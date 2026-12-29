package com.teiker.vpn.vpn

import android.net.VpnService
import com.teiker.vpn.data.VpnProfile

/**
 * Ядро туннеля. Реализация сама создаёт TUN через переданный VpnService (PlatformInterface.openTun)
 * и поднимает прокси-протокол.
 */
interface TunnelEngine {
    /** true, если ядро реально присутствует и может поднять туннель. */
    fun isAvailable(): Boolean

    /** Сообщение последней ошибки запуска (показывается пользователю). */
    val lastError: String? get() = null

    /**
     * Запускает туннель для профиля.
     * @param includePackages приложения, которым разрешён VPN (режим «Только выбранные»)
     * @param excludePackages приложения, идущие мимо VPN (режим «Все, кроме выбранных»)
     */
    fun start(
        service: VpnService,
        profile: VpnProfile,
        includePackages: List<String>,
        excludePackages: List<String>
    ): Boolean

    /** Останавливает туннель и освобождает ресурсы. */
    fun stop()
}

/** Заглушка на случай, если ядро недоступно. */
object DemoEngine : TunnelEngine {
    override fun isAvailable(): Boolean = false
    override fun start(
        service: VpnService,
        profile: VpnProfile,
        includePackages: List<String>,
        excludePackages: List<String>
    ): Boolean = false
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
