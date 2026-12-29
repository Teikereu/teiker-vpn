package com.teiker.vpn.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** Результат проверки пинга сервера. */
sealed interface PingState {
    data object Testing : PingState
    data class Ok(val ms: Long) : PingState
    data class Failed(val reason: String? = null) : PingState
}

/**
 * Проверка «пинга» сервера — измеряется время установки TCP-соединения с host:port ключа
 * (с резолвом имени хоста, если это домен). Работает для VLESS/VMess/Trojan/Shadowsocks,
 * не требует поднятого VPN и не зависит от ядра.
 */
object PingManager {

    private const val DEFAULT_TIMEOUT_MS = 3000
    private const val MAX_PARALLEL = 8

    private val _results = MutableStateFlow<Map<String, PingState>>(emptyMap())
    val results: StateFlow<Map<String, PingState>> = _results

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var allJob: Job? = null

    /** Параллельно проверяет все серверы списка (не больше 8 одновременно). */
    fun pingAll(profiles: List<VpnProfile>, timeoutMs: Int = DEFAULT_TIMEOUT_MS) {
        allJob?.cancel()
        if (profiles.isEmpty()) return
        _results.value = profiles.associate { it.id to PingState.Testing }
        val job = scope.launch {
            val semaphore = Semaphore(MAX_PARALLEL)
            profiles.map { profile ->
                launch {
                    semaphore.withPermit {
                        val state = measure(profile, timeoutMs)
                        _results.value = _results.value + (profile.id to state)
                    }
                }
            }.joinAll()
        }
        allJob = job
    }

    /** Перепроверяет один сервер. */
    fun pingOne(profile: VpnProfile, timeoutMs: Int = DEFAULT_TIMEOUT_MS) {
        scope.launch {
            _results.value = _results.value + (profile.id to PingState.Testing)
            val state = measure(profile, timeoutMs)
            _results.value = _results.value + (profile.id to state)
        }
    }

    fun clear(id: String) {
        _results.value = _results.value - id
    }

    private suspend fun measure(profile: VpnProfile, timeoutMs: Int): PingState =
        withContext(Dispatchers.IO) {
            try {
                if (profile.host.isBlank() || profile.port <= 0) {
                    return@withContext PingState.Failed("нет адреса сервера")
                }
                val address = InetAddress.getByName(profile.host)
                val start = System.nanoTime()
                Socket().use { socket ->
                    socket.tcpNoDelay = true
                    socket.connect(InetSocketAddress(address, profile.port), timeoutMs)
                }
                val ms = (System.nanoTime() - start) / 1_000_000L
                PingState.Ok(ms)
            } catch (t: Throwable) {
                PingState.Failed(t.message)
            }
        }
}
