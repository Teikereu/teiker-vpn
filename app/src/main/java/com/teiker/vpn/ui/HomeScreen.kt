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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.teiker.vpn.ui.theme.BrandGradient
import com.teiker.vpn.ui.theme.Danger
import com.teiker.vpn.ui.theme.Emerald
import com.teiker.vpn.ui.theme.IdleGradient
import com.teiker.vpn.ui.theme.OnlineGradient
import com.teiker.vpn.ui.theme.StrokeColor
import com.teiker.vpn.ui.theme.Success
import com.teiker.vpn.ui.theme.TextMuted
import com.teiker.vpn.ui.theme.TextPrimary
import com.teiker.vpn.ui.theme.TextSecondary
import com.teiker.vpn.ui.theme.WarmGradient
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
            logText = if (state.state == VpnState.DISCONNECTED) "" else EngineLog.read(context, 4000)
            delay(2000)
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(14.dp))

        // Шапка: знак бренда, название и статус.
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrandMark(40.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "TeikerVPN",
                    style = TextStyle(
                        brush = Brush.linearGradient(BrandGradient),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp
                    )
                )
                Text(
                    "Приватный туннель",
                    color = TextMuted,
                    fontSize = 11.sp,
                    letterSpacing = 0.4.sp
                )
            }
            StatusPill(state.state)
        }

        // Новогодний сезон: праздничная плашка с золотой звездой.
        if (isNewYearSeason()) {
            Spacer(Modifier.height(12.dp))
            NewYearBanner(Modifier.align(Alignment.CenterHorizontally))
        }

        Spacer(Modifier.height(10.dp))

        ConnectHero(state = state.state, elapsed = elapsed, onClick = ::toggle)

        if (state.state == VpnState.ERROR && !state.message.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            ErrorBanner(state.message.orEmpty())
        } else if (state.state == VpnState.DISCONNECTED && profiles.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            InfoCard("Вставьте ключ подключения во вкладке «Ключи», чтобы подключиться.")
        }

        if (!crashText.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            CrashCard(crashText.orEmpty()) {
                crashText = null
                runCatching { java.io.File(context.filesDir, TeikerApp.CRASH_FILE).delete() }
            }
        }

        Spacer(Modifier.height(14.dp))

        ActiveKeyCard(
            name = activeProfile?.name ?: "Ключ не выбран",
            detail = activeProfile?.let { "${it.protocol.title} · ${it.endpoint}" }
                ?: "Добавьте vless / vmess / trojan / ss",
            onClick = onOpenKeys
        )

        Spacer(Modifier.height(12.dp))

        StatsCard(tx = tx, rx = rx, elapsed = elapsed)

        Spacer(Modifier.height(10.dp))

        Row(
            Modifier
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(50))
                .clickable { UpdateManager.check(context, manual = true) }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = TextMuted, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                "Проверить обновления · v${BuildConfig.VERSION_NAME}",
                color = TextSecondary,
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
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SectionLabel("Журнал ядра")
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("TeikerVPN log", text))
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(5.dp))
                Text("Скопировать", color = AccentCyan, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = text,
            color = TextSecondary,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            maxLines = 30,
            overflow = TextOverflow.Ellipsis
        )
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
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .clip(shape)
            .background(tint.copy(alpha = 0.13f))
            .border(1.dp, tint.copy(alpha = 0.32f), shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(tint))
        Spacer(Modifier.width(6.dp))
        Text(label, color = tint, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ConnectHero(state: VpnState, elapsed: Long, onClick: () -> Unit) {
    val connected = state == VpnState.CONNECTED
    val connecting = state == VpnState.CONNECTING
    val failed = state == VpnState.ERROR

    val transition = rememberInfiniteTransition(label = "hero")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.42f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "pulse"
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.38f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "pulseAlpha"
    )
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            tween(if (connecting) 1200 else 9000, easing = LinearEasing),
            RepeatMode.Restart
        ),
        label = "angle"
    )

    val stateColor = when {
        connected -> Emerald
        connecting -> Warning
        failed -> Danger
        else -> Accent
    }
    val discGradient = when {
        connected -> OnlineGradient
        connecting -> WarmGradient
        failed -> listOf(Danger, AccentViolet)
        else -> IdleGradient
    }

    // fillMaxWidth — иначе колонка сжимается по ширине орба (292dp) и встаёт к левому краю
    // родительской колонки: кнопка оказывалась смещена левее центра экрана.
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(292.dp), contentAlignment = Alignment.Center) {
            // Мягкое свечение
            Box(
                Modifier
                    .size(276.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(stateColor.copy(alpha = 0.22f), Color.Transparent)
                        )
                    )
            )

            // Пульсирующая волна
            Box(
                Modifier
                    .size(196.dp)
                    .graphicsLayer {
                        scaleX = if (connected || connecting) pulse else 1f
                        scaleY = if (connected || connecting) pulse else 1f
                        alpha = if (connected || connecting) pulseAlpha else 0f
                    }
                    .clip(CircleShape)
                    .background(stateColor.copy(alpha = 0.35f))
            )

            // Внешняя тонкая окружность
            Box(
                Modifier
                    .size(256.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.07f), CircleShape)
            )

            // Вращающееся градиентное кольцо-орбита
            Canvas(
                Modifier
                    .size(236.dp)
                    .graphicsLayer { rotationZ = angle }
            ) {
                val stroke = 4.dp.toPx()
                val inset = stroke / 2f
                drawArc(
                    brush = Brush.sweepGradient(
                        BrandGradient + listOf(BrandGradient.first())
                    ),
                    startAngle = -90f,
                    sweepAngle = if (connected) 360f else 250f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - stroke, size.height - stroke)
                )
            }

            // Главная кнопка подключения: только значок, строго по центру
            Box(
                Modifier
                    .size(180.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(discGradient))
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.matchParentSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
                            center = Offset(size.width * 0.32f, size.height * 0.22f),
                            radius = size.width * 0.72f
                        ),
                        radius = size.width / 2f
                    )
                }
                if (connecting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 5.dp,
                        modifier = Modifier.size(54.dp)
                    )
                } else {
                    Icon(
                        Icons.Rounded.PowerSettingsNew,
                        contentDescription = if (connected) "Отключить" else "Подключить",
                        tint = Color.White,
                        modifier = Modifier.size(84.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = when {
                connected -> "Защищено"
                connecting -> "Подключаемся…"
                failed -> "Ошибка подключения"
                else -> "VPN выключен"
            },
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.3).sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = when {
                connected -> "Сессия ${formatDuration(elapsed)} · нажмите, чтобы отключить"
                connecting -> "Устанавливаем защищённый туннель"
                failed -> "Нажмите, чтобы попробовать снова"
                else -> "Нажмите, чтобы включить защиту"
            },
            color = TextSecondary,
            fontSize = 12.5.sp
        )
    }
}

@Composable
private fun ActiveKeyCard(name: String, detail: String, onClick: () -> Unit) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(AccentCyan.copy(alpha = 0.30f), AccentViolet.copy(alpha = 0.20f))
                        )
                    )
                    .border(1.dp, AccentCyan.copy(alpha = 0.32f), RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                SectionLabel("Активный ключ")
                Spacer(Modifier.height(3.dp))
                Text(
                    name,
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    detail,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted)
        }
    }
}

@Composable
private fun StatsCard(tx: Long, rx: Long, elapsed: Long) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatCell(Icons.Rounded.ArrowUpward, formatBytes(tx), "Отдано", Accent, Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(36.dp).background(StrokeColor))
            StatCell(Icons.Rounded.ArrowDownward, formatBytes(rx), "Принято", AccentCyan, Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(36.dp).background(StrokeColor))
            StatCell(Icons.Rounded.Timer, formatDuration(elapsed), "Время", AccentViolet, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatCell(
    icon: ImageVector,
    value: String,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(value, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
        Spacer(Modifier.height(1.dp))
        Text(label, color = TextMuted, fontSize = 11.sp)
    }
}

@Composable
private fun ErrorBanner(message: String) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Danger.copy(alpha = 0.12f))
            .border(1.dp, Danger.copy(alpha = 0.35f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, tint = Danger, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(message, color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun CrashCard(text: String, onDismiss: () -> Unit) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            "Прошлый запуск завершился ошибкой",
            color = Danger,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = text,
            color = TextSecondary,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            maxLines = 12,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Скрыть",
            color = Accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun InfoCard(text: String) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text,
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
    }
}
