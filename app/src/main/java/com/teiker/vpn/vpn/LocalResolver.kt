package com.teiker.vpn.vpn

import android.net.ConnectivityManager
import android.net.DnsResolver
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.CancellationSignal
import android.system.ErrnoException
import androidx.annotation.RequiresApi
import io.nekohasekai.libbox.ExchangeContext
import io.nekohasekai.libbox.LocalDNSTransport
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Системный DNS Android для ядра sing-box (DNS-сервер типа "local").
 *
 * Ядро использует его, чтобы резолвить домен самого VPN-сервера (domain_resolver: "local")
 * и любые запросы к локальному DNS. Без него Go-резолвер не видит DNS-серверы Android
 * (нет /etc/resolv.conf), и подключение к серверу по доменному имени не поднимается.
 *
 * Android 10+ (API 29) — DnsResolver.rawQuery/query по конкретной сети (обход VPN,
 * т.к. наше приложение исключено из туннеля). Android 8–9 — Network.getAllByName.
 */
object LocalResolver : LocalDNSTransport {

    private const val RCODE_SERVFAIL = 2
    private const val RCODE_NXDOMAIN = 3
    private const val TIMEOUT_SECONDS = 15L

    private val executor = Executors.newCachedThreadPool()

    override fun raw(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /** Сеть, по которой реально идёт трафик приложения (не наш VPN). */
    private fun defaultNetwork(): Network? {
        val manager: ConnectivityManager = SingBoxEngine.connectivity() ?: return null
        val active = manager.activeNetwork
        if (active != null) {
            val caps = manager.getNetworkCapabilities(active)
            if (caps != null && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return active
        }
        for (network in manager.allNetworks) {
            val caps = manager.getNetworkCapabilities(network) ?: continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return network
        }
        return null
    }

    override fun exchange(ctx: ExchangeContext, message: ByteArray) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            ctx.errorCode(RCODE_SERVFAIL)
            return
        }
        exchangeApi29(ctx, message)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun exchangeApi29(ctx: ExchangeContext, message: ByteArray) {
        val network = defaultNetwork()
        if (network == null) {
            ctx.errorCode(RCODE_SERVFAIL)
            return
        }
        val latch = CountDownLatch(1)
        val signal = CancellationSignal()
        val settled = AtomicBoolean(false)

        ctx.onCancel {
            if (settled.compareAndSet(false, true)) {
                runCatching { signal.cancel() }
                latch.countDown()
            }
        }

        val callback = object : DnsResolver.Callback<ByteArray> {
            override fun onAnswer(answer: ByteArray, rcode: Int) {
                if (settled.compareAndSet(false, true)) {
                    if (rcode == 0) ctx.rawSuccess(answer) else ctx.errorCode(rcode)
                    latch.countDown()
                }
            }

            override fun onError(error: DnsResolver.DnsException) {
                if (settled.compareAndSet(false, true)) {
                    val cause = error.cause
                    if (cause is ErrnoException) {
                        ctx.errnoCode(cause.errno)
                    } else {
                        ctx.errorCode(RCODE_SERVFAIL)
                    }
                    latch.countDown()
                }
            }
        }

        DnsResolver.getInstance().rawQuery(
            network,
            message,
            DnsResolver.FLAG_NO_RETRY,
            executor,
            signal,
            callback
        )
        if (!latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS) && settled.compareAndSet(false, true)) {
            runCatching { signal.cancel() }
            ctx.errorCode(RCODE_SERVFAIL)
        }
    }

    override fun lookup(ctx: ExchangeContext, network: String, domain: String) {
        val current = defaultNetwork()
        if (current == null) {
            ctx.errorCode(RCODE_SERVFAIL)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            lookupApi29(ctx, current, network, domain)
        } else {
            lookupLegacy(ctx, current, domain)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun lookupApi29(ctx: ExchangeContext, net: Network, network: String, domain: String) {
        val latch = CountDownLatch(1)
        val signal = CancellationSignal()
        val settled = AtomicBoolean(false)

        ctx.onCancel {
            if (settled.compareAndSet(false, true)) {
                runCatching { signal.cancel() }
                latch.countDown()
            }
        }

        val callback = object : DnsResolver.Callback<List<InetAddress>> {
            override fun onAnswer(answer: List<InetAddress>, rcode: Int) {
                if (settled.compareAndSet(false, true)) {
                    if (rcode == 0) {
                        ctx.success(answer.mapNotNull { it?.hostAddress }.joinToString("\n"))
                    } else {
                        ctx.errorCode(rcode)
                    }
                    latch.countDown()
                }
            }

            override fun onError(error: DnsResolver.DnsException) {
                if (settled.compareAndSet(false, true)) {
                    val cause = error.cause
                    if (cause is ErrnoException) {
                        ctx.errnoCode(cause.errno)
                    } else {
                        ctx.errorCode(RCODE_SERVFAIL)
                    }
                    latch.countDown()
                }
            }
        }

        val type = when {
            network.endsWith("4") -> DnsResolver.TYPE_A
            network.endsWith("6") -> DnsResolver.TYPE_AAAA
            else -> -1
        }
        if (type != -1) {
            DnsResolver.getInstance().query(
                net, domain, type, DnsResolver.FLAG_NO_RETRY, executor, signal, callback
            )
        } else {
            DnsResolver.getInstance().query(
                net, domain, DnsResolver.FLAG_NO_RETRY, executor, signal, callback
            )
        }
        if (!latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS) && settled.compareAndSet(false, true)) {
            runCatching { signal.cancel() }
            ctx.errorCode(RCODE_SERVFAIL)
        }
    }

    @Suppress("DEPRECATION")
    private fun lookupLegacy(ctx: ExchangeContext, net: Network, domain: String) {
        try {
            val answer = net.getAllByName(domain)
            ctx.success(answer.mapNotNull { it?.hostAddress }.joinToString("\n"))
        } catch (e: UnknownHostException) {
            ctx.errorCode(RCODE_NXDOMAIN)
        } catch (t: Throwable) {
            ctx.errorCode(RCODE_SERVFAIL)
        }
    }
}
