package com.teiker.vpn.vpn

import android.net.VpnService
import com.teiker.vpn.data.VpnProfile
import java.lang.reflect.Proxy

/**
 * Адаптер к ядру sing-box (libbox.aar) через рефлексию,
 * чтобы проект собирался и без подключённого AAR.
 *
 * Когда AAR добавлен (см. README, раздел «Ядро туннеля»), isAvailable() == true и сервис
 * поднимает настоящий туннель: libbox вызывает PlatformInterface.openTun(...) — адаптер
 * создаёт TUN из переданного Builder и отдаёт ядру файловый дескриптор.
 *
 * ВАЖНО: имена классов и сигнатуры соответствуют libbox из sing-box 1.8–1.11.
 * Если AAR другой версии и что-то не совпало, start() вернёт false —
 * сервис покажет ошибку, а адаптер нужно подправить под конкретную версию.
 */
object SingBoxEngine : TunnelEngine {

    private const val LIBBOX_CLASS = "com.sagernet.libbox.Libbox"
    private const val PLATFORM_CLASS = "com.sagernet.libbox.PlatformInterface"

    private val libboxClass: Class<*>? by lazy {
        runCatching { Class.forName(LIBBOX_CLASS) }.getOrNull()
    }

    @Volatile
    private var service: Any? = null

    override fun isAvailable(): Boolean = libboxClass != null

    override fun start(
        builder: VpnService.Builder,
        profile: VpnProfile,
        protect: (Int) -> Boolean
    ): Boolean {
        val cls = libboxClass ?: return false
        val instance = runCatching { cls.getField("INSTANCE").get(null) }.getOrNull() ?: return false
        val platformClass = runCatching { Class.forName(PLATFORM_CLASS) }.getOrNull() ?: return false

        val platform = Proxy.newProxyInstance(
            platformClass.classLoader,
            arrayOf(platformClass)
        ) { _, method, args ->
            when (method.name) {
                // Ядро просит TUN — отдаём дескриптор, построенный из нашего Builder
                // (в нём уже адреса, маршруты, DNS и списки allowed/disallowed приложений).
                "openTun" -> runCatching { builder.establish()?.detachFd() ?: -1 }.getOrDefault(-1)
                // Ядро защищает свои сокеты от петли маршрутизации.
                "autoDetectInterfaceControl" -> {
                    (args?.firstOrNull() as? Int)?.let { protect(it) }
                    null
                }
                "useProcFS" -> true
                "usePlatformAutoDetectInterfaceControl" -> true
                "usePlatformInterface" -> false
                "usePlatformSocketOptions" -> false
                else -> defaultValue(method.returnType)
            }
        }

        val config = SingBoxConfig.build(profile)
        val newService = cls.methods.firstOrNull {
            it.name == "newService" && it.parameterTypes.size == 2
        } ?: return false

        return runCatching {
            val svc = newService.invoke(instance, platform, config) ?: return false
            svc.javaClass.getMethod("start").invoke(svc)
            service = svc
            true
        }.getOrDefault(false)
    }

    override fun stop() {
        val svc = service ?: return
        service = null
        runCatching { svc.javaClass.getMethod("close").invoke(svc) }
            .recoverCatching { svc.javaClass.getMethod("stop").invoke(svc) }
    }

    private fun defaultValue(type: Class<*>): Any? = when (type) {
        Boolean::class.javaPrimitiveType, java.lang.Boolean::class.java -> false
        Int::class.javaPrimitiveType, java.lang.Integer::class.java -> 0
        Long::class.javaPrimitiveType, java.lang.Long::class.java -> 0L
        else -> null
    }
}
