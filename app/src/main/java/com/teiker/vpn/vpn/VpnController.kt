package com.teiker.vpn.vpn

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class VpnState { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

data class VpnUiState(
    val state: VpnState = VpnState.DISCONNECTED,
    val message: String? = null,
    val profileName: String? = null,
    val connectedAt: Long = 0L
)

/** Единая точка управления туннелем для UI. Состояние обновляет TeikerVpnService в этом же процессе. */
object VpnController {

    private val _state = MutableStateFlow(VpnUiState())
    val state: StateFlow<VpnUiState> = _state

    /** Запуск сервиса. Согласие на VPN (VpnService.prepare) должно быть получено заранее в Activity. */
    fun start(context: Context) {
        _state.value = VpnUiState(VpnState.CONNECTING)
        val intent = Intent(context, TeikerVpnService::class.java)
            .setAction(TeikerVpnService.ACTION_CONNECT)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        val intent = Intent(context, TeikerVpnService::class.java)
            .setAction(TeikerVpnService.ACTION_DISCONNECT)
        runCatching { context.startService(intent) }
    }

    internal fun update(ui: VpnUiState) {
        _state.value = ui
    }
}
