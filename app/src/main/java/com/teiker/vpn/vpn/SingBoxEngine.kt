package com.teiker.vpn.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.system.OsConstants
import android.util.Log
import com.teiker.vpn.BuildConfig
import com.teiker.vpn.data.VpnProfile
import io.nekohasekai.libbox.BridgeOptions
import io.nekohasekai.libbox.BridgeSession
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.NeighborUpdateListener
import io.nekohasekai.libbox.NetworkInterface as LibboxNetworkInterface
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.Notification
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.PlatformUser
import io.nekohasekai.libbox.SetupOptions
import io.nekohasekai.libbox.ShellSession
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.SystemProxyStatus
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import java.io.File
import java.net.Inet6Address
import java.net.InterfaceAddress
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ядро туннеля на sing-box (libbox 1.14.12, пакет io.nekohasekai.libbox).
 *
 * Поток: Libbox.setup(...) → Libbox.newCommandServer(handler, platform) → start() →
 * startOrReloadService(json-конфиг, OverrideOptions()). Во время запуска ядро вызывает
 * PlatformInterface.openTun(TunOptions) — сервис создаёт TUN через VpnService.Builder
 * и возвращает файловый дескриптор.
 */
object SingBoxEngine : TunnelEngine {

    private const val TAG = "SingBoxEngine"

    @Volatile
    private var commandServer: CommandServer? = null
    @Volatile
    private var platform: PlatformImpl? = null
    @Volatile
    private var service: TeikerVpnService? = null
    private val setupDone = AtomicBoolean(false)

    @Volatile
    override var lastError: String? = null
        private set

    override fun isAvailable(): Boolean = true

    /** ConnectivityManager приложения (нужен платформенному резолверу DNS и списку интерфейсов). */
    internal fun connectivity(): ConnectivityManager? {
        val svc = service ?: return null
        return svc.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    }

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
            ensureSetup(svc)
            val plat = PlatformImpl()
            platform = plat
            val server = Libbox.newCommandServer(HandlerImpl(), plat)
            if (server == null) {
                lastError = "ядро не вернуло CommandServer"
                stop()
                return false
            }
            server.start()
            commandServer = server
            val config = SingBoxConfig.build(profile)
            server.startOrReloadService(config, OverrideOptions())
            true
        } catch (t: Throwable) {
            Log.e(TAG, "start failed", t)
            lastError = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
            stop()
            false
        }
    }

    override fun stop() {
        val server = commandServer
        commandServer = null
        if (server != null) {
            runCatching { server.closeService() }
            runCatching { server.close() }
        }
        platform?.stopMonitor()
        platform = null
        service?.closeTun()
        service = null
    }

    private fun ensureSetup(context: Context) {
        if (setupDone.get()) return
        synchronized(this) {
            if (setupDone.get()) return
            val base = File(context.filesDir, "libbox").apply { mkdirs() }
            val work = File(context.cacheDir, "libbox").apply { mkdirs() }
            val options = SetupOptions()
            options.basePath = base.absolutePath
            options.workingPath = work.absolutePath
            options.tempPath = context.cacheDir.absolutePath
            options.fixAndroidStack = true
            options.logMaxLines = 300
            options.debug = false
            options.appVersion = BuildConfig.VERSION_NAME
            Libbox.setup(options)
            setupDone.set(true)
        }
    }

    /** Обработчик команд ядра (то, что sing-box просит у приложения во время работы). */
    private class HandlerImpl : CommandServerHandler {
        override fun connectSSHAgent(): Int = -1

        override fun getSystemProxyStatus(): SystemProxyStatus = SystemProxyStatus().apply {
            available = false
            enabled = false
        }

        override fun serviceReload() = Unit
        override fun serviceStop() = Unit
        override fun setSystemProxyEnabled(enabled: Boolean) = Unit
        override fun triggerNativeCrash() = Unit

        override fun writeDebugMessage(message: String) {
            Log.d("libbox", message)
        }
    }

    /** Мост между sing-box и Android: TUN, защита сокетов, отслеживание сети по умолчанию. */
    private class PlatformImpl : PlatformInterface {

        private var monitorCallback: ConnectivityManager.NetworkCallback? = null
        private var currentListener: InterfaceUpdateListener? = null

        private fun cm(): ConnectivityManager? = SingBoxEngine.connectivity()

        override fun openTun(options: TunOptions): Int {
            val svc = SingBoxEngine.service ?: throw IllegalStateException("VPN-сервис не запущен")
            return svc.createTun(options)
        }

        override fun autoDetectInterfaceControl(fd: Int) {
            SingBoxEngine.service?.let { svc -> runCatching { svc.protect(fd) } }
        }

        override fun usePlatformAutoDetectInterfaceControl(): Boolean = true

        override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
            stopMonitor()
            currentListener = listener
            val manager = cm() ?: return

            // Сразу сообщаем ядру текущий интерфейс сети по умолчанию — не ждём колбэка.
            // Без этого (или без разрешения ACCESS_NETWORK_STATE, когда ConnectivityManager
            // бросает SecurityException) sing-box не знает, к какому интерфейсу привязывать
            // исходящие сокеты, и подключение есть, а трафик не идёт.
            reportCurrentInterface(manager, listener)

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    reportNetwork(manager, network, listener)
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    reportNetwork(manager, network, listener)
                }

                override fun onLost(network: Network) {
                    runCatching { listener.updateDefaultInterface("", -1, false, false) }
                }
            }
            monitorCallback = callback
            runCatching { manager.registerDefaultNetworkCallback(callback) }
        }

        override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
            currentListener = null
            stopMonitor()
        }

        fun stopMonitor() {
            currentListener = null
            val cb = monitorCallback ?: return
            monitorCallback = null
            cm()?.let { manager -> runCatching { manager.unregisterNetworkCallback(cb) } }
        }

        private fun reportCurrentInterface(manager: ConnectivityManager, listener: InterfaceUpdateListener) {
            runCatching {
                val active = manager.activeNetwork
                if (active != null) {
                    val caps = manager.getNetworkCapabilities(active)
                    if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                        if (reportNetwork(manager, active, listener)) return
                    }
                }
                // Запасной вариант: ищем любую не-VPN сеть с интернетом.
                for (network in manager.allNetworks) {
                    val caps = manager.getNetworkCapabilities(network) ?: continue
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                    if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                        if (reportNetwork(manager, network, listener)) return
                    }
                }
                runCatching { listener.updateDefaultInterface("", -1, false, false) }
            }
        }

        private fun reportNetwork(manager: ConnectivityManager, network: Network, listener: InterfaceUpdateListener): Boolean {
            return try {
                val lp = manager.getLinkProperties(network) ?: return false
                val name = lp.interfaceName ?: return false
                val index = java.net.NetworkInterface.getByName(name)?.index ?: return false
                listener.updateDefaultInterface(name, index, false, false)
                true
            } catch (t: Throwable) {
                false
            }
        }

        /**
         * ВАЖНО: ядро спрашивает список интерфейсов именно здесь (UsePlatformNetworkInterfaces = true).
         * Раньше метод возвращал null — ядро видело 0 интерфейсов, монитор не мог найти
         * интерфейс по индексу (ByIndex) и не выставлял default interface. В итоге
         * auto_detect_interface не мог привязать исходящие сокеты, и трафик не шёл.
         */
        override fun getInterfaces(): NetworkInterfaceIterator {
            val result = ArrayList<LibboxNetworkInterface>()
            try {
                val manager = cm()
                if (manager != null) {
                    val javaInterfaces = java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                    for (network in manager.allNetworks) {
                        try {
                            val lp = manager.getLinkProperties(network) ?: continue
                            val caps = manager.getNetworkCapabilities(network) ?: continue
                            val name = lp.interfaceName ?: continue
                            val nif = javaInterfaces.firstOrNull { it.name == name } ?: continue

                            val dns = lp.dnsServers.mapNotNull { it.hostAddress }
                            val gateways = lp.routes
                                .filter { it.destination.prefixLength == 0 }
                                .mapNotNull { it.gateway }
                                .filterNot { it.isAnyLocalAddress }
                                .mapNotNull { it.hostAddress }
                            val type = when {
                                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Libbox.InterfaceTypeWIFI
                                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Libbox.InterfaceTypeCellular
                                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Libbox.InterfaceTypeEthernet
                                else -> Libbox.InterfaceTypeOther
                            }
                            var flags = 0
                            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                                flags = OsConstants.IFF_UP or OsConstants.IFF_RUNNING
                            }
                            if (nif.isLoopback) flags = flags or OsConstants.IFF_LOOPBACK
                            if (nif.isPointToPoint) flags = flags or OsConstants.IFF_POINTOPOINT
                            if (nif.supportsMulticast()) flags = flags or OsConstants.IFF_MULTICAST
                            var mtu = 1500
                            try {
                                mtu = nif.mtu
                            } catch (_: Throwable) {
                            }
                            val addresses = nif.interfaceAddresses.mapNotNull { it.toPrefixString() }

                            val ni = LibboxNetworkInterface()
                            ni.setIndex(nif.index)
                            ni.setMTU(mtu)
                            ni.setName(name)
                            ni.setAddresses(StringIteratorImpl(addresses))
                            ni.setFlags(flags)
                            ni.setType(type)
                            ni.setDNSServer(StringIteratorImpl(dns))
                            ni.setGateway(StringIteratorImpl(gateways))
                            ni.setMetered(!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
                            result.add(ni)
                        } catch (t: Throwable) {
                            Log.w(TAG, "skip interface", t)
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "getInterfaces failed", t)
            }
            return NetworkInterfaceIteratorImpl(result)
        }
        override fun includeAllNetworks(): Boolean = false
        override fun localDNSTransport(): LocalDNSTransport = LocalResolver
        override fun lookupSFTPServer(): String? = null
        override fun lookupUser(username: String): PlatformUser? = null
        override fun readSystemSSHHostKey(): String? = null
        override fun readWIFIState(): WIFIState? = null
        override fun registerMyInterface(name: String) = Unit
        override fun sendNotification(notification: Notification) = Unit
        override fun cancelNotification(identifier: String, typeID: Int) = Unit
        override fun checkPlatformShell() = Unit
        override fun clearDNSCache() = Unit
        override fun closeNeighborMonitor(listener: NeighborUpdateListener) = Unit
        override fun startNeighborMonitor(listener: NeighborUpdateListener) = Unit
        override fun tailscaleHostname(): String? = null
        override fun underAppStore(): Boolean = false
        override fun underNetworkExtension(): Boolean = false
        override fun usePlatformBridge(): Boolean = false
        override fun usePlatformShell(): Boolean = false
        override fun createBridge(options: BridgeOptions): BridgeSession? = null
        override fun openShellSession(
            user: PlatformUser,
            command: String,
            environ: StringIterator,
            term: String,
            rows: Int,
            cols: Int
        ): ShellSession? = null

        override fun findConnectionOwner(
            ipProtocol: Int,
            sourceAddress: String,
            sourcePort: Int,
            destinationAddress: String,
            destinationPort: Int
        ): ConnectionOwner {
            throw Exception("connection owner not found")
        }
    }
}

/** Реализация StringIterator из libbox для передачи списков строк в ядро. */
private class StringIteratorImpl(values: List<String>) : StringIterator {
    private val items = values.toList()
    private var pos = 0

    override fun hasNext(): Boolean = pos < items.size
    override fun len(): Int = items.size - pos
    override fun next(): String = if (pos < items.size) items[pos++] else ""
}

/** Реализация NetworkInterfaceIterator из libbox: ядро забирает через неё список интерфейсов. */
private class NetworkInterfaceIteratorImpl(values: List<LibboxNetworkInterface>) : NetworkInterfaceIterator {
    private val items = values.toList()
    private var pos = 0

    override fun hasNext(): Boolean = pos < items.size
    override fun next(): LibboxNetworkInterface = items[pos++]
}

/** "адрес/префикс" в формате, который понимает netip.MustParsePrefix в ядре. */
private fun InterfaceAddress.toPrefixString(): String? = runCatching {
    val addr = address ?: return null
    if (addr is Inet6Address) {
        "${Inet6Address.getByAddress(addr.address).hostAddress}/$networkPrefixLength"
    } else {
        "${addr.hostAddress}/$networkPrefixLength"
    }
}.getOrNull()
