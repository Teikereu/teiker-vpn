package com.teiker.vpn.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.teiker.vpn.BuildConfig
import com.teiker.vpn.TeikerApp
import com.teiker.vpn.data.ProfileStore
import com.teiker.vpn.ui.theme.Accent
import com.teiker.vpn.ui.theme.AccentCyan
import com.teiker.vpn.ui.theme.AccentViolet
import com.teiker.vpn.ui.theme.CardBg
import com.teiker.vpn.ui.theme.Danger
import com.teiker.vpn.ui.theme.StrokeColor
import com.teiker.vpn.ui.theme.Success
import com.teiker.vpn.ui.theme.TextPrimary
import com.teiker.vpn.ui.theme.TextSecondary
import com.teiker.vpn.ui.theme.Warning
import com.teiker.vpn.update.UpdateManager
import com.teiker.vpn.vpn.EngineLog
import com.teiker.vpn.vpn.VpnController
import com.teiker.vpn.vpn.VpnState
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(onOpenKeys: () -> Unit) {
    val context = LocalContext.current
    val store = remember { ProfileStore.get(context) }
    val state by VpnController.state.collectAsState()
    val profiles by store.profiles.collectAsState()
    val selectedId by store.selectedProfileId.collectAsState()
    val activeProfile = profiles.firstOrNull { it.id == selectedId } ?: profiles.firstOrNull()

    // Если прошлый запуск завершился падением — показываем сохранённый стек.
    var crashText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val file = java.io.File(context.filesDir, TeikerApp.CRASH_FILE)
        if (file.exists()) {
            crashText = runCatching { file.readText().take(900) }.getOrNull()
        }
    }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) VpnController.start(context)
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* уведомление о VPN необязательно для работы туннеля */ }

    val connected = state.state == VpnState.CONNECTED
    val connecting = state.state == VpnState.CONNECTING

    fun toggle() {
        if (connected || connecting) {
            VpnController.stop(context)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val prepare = VpnService.prepare(context)
        if (prepare != null) consentLauncher.launch(prepare)
        else VpnController.start(context)
    }

    // Счётчики трафика и время сессии.
    var tx by remember { mutableLongStateOf(0L) }
    var rx by remember { mutableLongStateOf(0L) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val sessionBase = remember(state.connectedAt) {
        Pair(TrafficStats.getTotalTxBytes(), TrafficStats.getTotalRxBytes())
    }

    LaunchedEffect(connected, state.connectedAt) {
        if (!connected) {
            tx = 0L
            rx = 0L
            return@LaunchedEffect
        }
        while (true) {
            val t = TrafficStats.getTotalTxBytes()
            val r = TrafficStats.getTotalRxBytes()
            if (t >= 0 && r >= 0 && sessionBase.first >= 0 && sessionBase.second >= 0) {
                tx = (t - sessionBase.first).coerceAtLeast(0)
                rx = (r - sessionBase.second).coerceAtLeast(0)
            }
            nowMs = System.currentTimeMillis()
            delay(1000)
        }
    }

    val elapsed = if (connected) (nowMs - state.connectedAt).coerceAtLeast(0) else 0L

    // Хвост журнала ядра для диагностики на устройстве.
    var logText by remember { mutableStateOf("") }
    LaunchedEffect(state.state) {
        while (true) {
            logText = if (state.state == VpnState.DISCONNECTED) "" else EngineLog.read(context, 1500)
            delay(2000)
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(8.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "teiker",
                style = TextStyle(
                    brush = Brush.linearGradient(listOf(Accent, AccentCyan)),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp
                )
            )
            StatusPill(state.state)
        }

        Spacer(Modifier.height(20.dp))

        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            ConnectOrb(state.state, onClick = ::toggle)
        }

        if (state.state == VpnState.ERROR && !state.message.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            ErrorBanner(state.message.orEmpty())
            Spacer(Modifier.height(8.dp))
        } else if (state.state == VpnState.DISCONNECTED && profiles.isEmpty()) {
            Spacer(Modifier.height(12.dp))
            InfoCard("Вставьте ключ подключения во вкладке «Ключи», чтобы подключиться.")
            Spacer(Modifier.height(8.dp))
        }

        if (!crashText.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            CrashCard(crashText.orEmpty()) {
                crashText = null
                runCatching { java.io.File(context.filesDir, TeikerApp.CRASH_FILE).delete() }
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(16.dp))

        ProfileCard(
            name = activeProfile?.name ?: "Ключ не выбран",
            detail = activeProfile?.let { "${it.protocol.title} · ${it.endpoint}" }
                ?: "Добавьте vless / vmess / trojan / ss",
            onClick = onOpenKeys
        )

        Spacer(Modifier.height(14.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatTile(
                icon = Icons.Rounded.ArrowUpward,
                label = "Отдано",
                value = formatBytes(tx),
                tint = Accent,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                icon = Icons.Rounded.ArrowDownward,
                label = "Принято",
                value = formatBytes(rx),
                tint = AccentCyan,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                icon = Icons.Rounded.Timer,
                label = "Время",
                value = formatDuration(elapsed),
                tint = AccentViolet,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(4.dp))

        TextButton(
            onClick = { UpdateManager.check(context, manual = true) },
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(6.dp))
            Text(
                "Проверить обновления · v${BuildConfig.VERSION_NAME}",
                color = Accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        if (logText.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            LogCard(context, logText)
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun LogCard(context: Context, text: String) {
    val shape = RoundedCornerShape(16.dp)
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = CardBg),
        modifier = Modifier.fillMaxWidth().border(1.dp, StrokeColor, shape)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                "ЖУРНАЛ ЯДРА",
                color = TextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = text,
                color = TextSecondary,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                maxLines = 30,
                overflow = TextOverflow.Ellipsis
            )
            TextButton(onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("teiker log", text))
            }) {
                Text("Скопировать журнал", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun StatusPill(state: VpnState) {
    val label: String
    val tint: Color
    when (state) {
        VpnState.CONNECTED -> {
            label = "Подключено"
            tint = Success
        }
        VpnState.CONNECTING -> {
            label = "Подключение"
            tint = Warning
        }
        VpnState.ERROR -> {
            label = "Ошибка"
            tint = Danger
        }
        VpnState.DISCONNECTED -> {
            label = "Отключено"
            tint = TextSecondary
        }
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(tint))
        Spacer(Modifier.size(6.dp))
        Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ConnectOrb(state: VpnState, onClick: () -> Unit) {
    val connected = state == VpnState.CONNECTED
    val connecting = state == VpnState.CONNECTING

    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.34f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "pulseScale"
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "pulseAlpha"
    )
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "spin"
    )

    val ringColor = if (connected) AccentCyan else if (connecting) Warning else Accent
    val orbBrush = if (connected) Brush.linearGradient(listOf(AccentCyan, Success))
    else if (connecting) Brush.linearGradient(listOf(Warning, Accent))
    else Brush.linearGradient(listOf(AccentViolet, Accent))
    val caption = when (state) {
        VpnState.CONNECTED -> "Отключить"
        VpnState.CONNECTING -> "Подключение…"
        else -> "Подключить"
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(280.dp),
            contentAlignment = Alignment.Center
        ) {
            // Внешнее кольцо-пульс
            Box(
                Modifier
                    .size(190.dp)
                    .graphicsLayer {
                        scaleX = if (connected || connecting) pulse else 1f
                        scaleY = if (connected || connecting) pulse else 1f
                        alpha = if (connected || connecting) pulseAlpha else 0f
                    }
                    .clip(CircleShape)
                    .background(ringColor.copy(alpha = 0.35f))
            )

            // Сияние
            Box(
                Modifier
                    .size(250.dp)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(ringColor.copy(alpha = 0.26f), Color.Transparent)))
            )

            // Вращающееся кольцо, пока идёт подключение
            if (connecting) {
                Box(
                    Modifier
                        .size(206.dp)
                        .graphicsLayer { rotationZ = spin * 360f }
                        .clip(CircleShape)
                        .border(3.dp, Accent.copy(alpha = 0.3f), CircleShape)
                )
            }

            // Круглая кнопка: только значок, строго по центру круга
            Box(
                Modifier
                    .size(188.dp)
                    .clip(CircleShape)
                    .background(orbBrush)
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center
            ) {
                if (connecting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 5.dp,
                        modifier = Modifier.size(52.dp)
                    )
                } else {
                    Icon(
                        Icons.Rounded.PowerSettingsNew,
                        contentDescription = caption,
                        tint = Color.White,
                        modifier = Modifier.size(84.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(2.dp))
        Text(
            text = caption,
            color = ringColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.3.sp
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileCard(name: String, detail: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Card(
        onClick = onClick,
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = CardBg),
        modifier = Modifier.fillMaxWidth().border(1.dp, StrokeColor, shape)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "АКТИВНЫЙ КЛЮЧ",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    name,
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    detail,
                    color = TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.size(10.dp))
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextSecondary)
        }
    }
}

@Composable
private fun StatTile(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(shape)
            .background(CardBg)
            .border(1.dp, StrokeColor, shape)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(6.dp))
        Text(value, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Text(label, color = TextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun ErrorBanner(message: String) {
    val shape = RoundedCornerShape(16.dp)
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = Danger.copy(alpha = 0.12f)),
        modifier = Modifier.fillMaxWidth().border(1.dp, Danger.copy(alpha = 0.35f), shape)
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, tint = Danger, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(10.dp))
            Text(message, color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun CrashCard(text: String, onDismiss: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = Danger.copy(alpha = 0.10f)),
        modifier = Modifier.fillMaxWidth().border(1.dp, Danger.copy(alpha = 0.3f), shape)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                "Прошлый запуск завершился ошибкой",
                color = Danger,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text,
                color = TextSecondary,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                maxLines = 12,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onDismiss) {
                Text("Скрыть", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun InfoCard(text: String) {
    val shape = RoundedCornerShape(16.dp)
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = CardBg),
        modifier = Modifier.fillMaxWidth().border(1.dp, StrokeColor, shape)
    ) {
        Text(
            text,
            color = TextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
}
