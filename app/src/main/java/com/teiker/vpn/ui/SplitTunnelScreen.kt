package com.teiker.vpn.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.teiker.vpn.data.ProfileStore
import com.teiker.vpn.data.RoutingMode
import com.teiker.vpn.traffic.AppInfo
import com.teiker.vpn.traffic.AppTrafficRepository
import com.teiker.vpn.ui.theme.Accent
import com.teiker.vpn.ui.theme.AccentCyan
import com.teiker.vpn.ui.theme.AccentViolet
import com.teiker.vpn.ui.theme.BrandGradient
import com.teiker.vpn.ui.theme.CardBg
import com.teiker.vpn.ui.theme.OnlineGradient
import com.teiker.vpn.ui.theme.StrokeColor
import com.teiker.vpn.ui.theme.StrokeSoft
import com.teiker.vpn.ui.theme.TextMuted
import com.teiker.vpn.ui.theme.TextPrimary
import com.teiker.vpn.ui.theme.TextSecondary
import com.teiker.vpn.ui.theme.Warning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SplitTunnelScreen() {
    val context = LocalContext.current
    val store = remember { ProfileStore.get(context) }
    val mode by store.routingMode.collectAsState()
    val selected by store.selectedPackages.collectAsState()
    val pinned by store.pinnedPackages.collectAsState()
    val repo = remember { AppTrafficRepository(context) }

    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var hasUsage by remember { mutableStateOf(repo.hasUsageAccess()) }
    var query by rememberSaveable { mutableStateOf("") }
    var showPicker by remember { mutableStateOf(false) }

    LaunchedEffect(hasUsage, pinned) {
        loading = true
        apps = withContext(Dispatchers.IO) { repo.loadApps(pinned) }
        loading = false
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) hasUsage = repo.hasUsageAccess()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter { it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    }

    val selectable = mode != RoutingMode.ALL
    val trackedCount = remember(apps, selected) { apps.count { it.packageName in selected } }
    val viaVpn = when (mode) {
        RoutingMode.ALL -> apps.size
        RoutingMode.ONLY_SELECTED -> trackedCount
        RoutingMode.ALL_EXCEPT -> (apps.size - trackedCount).coerceAtLeast(0)
    }
    val fraction = if (apps.isEmpty()) 0f else viaVpn.toFloat() / apps.size.toFloat()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxHeight().fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        "Контроль трафика",
                        color = TextPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.6).sp
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "Выберите, какие приложения идут через VPN, а какие — обычным маршрутом.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }

            // Переключатель режима
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(5.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        RoutingMode.entries.forEach { m ->
                            val active = mode == m
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(17.dp))
                                    .then(
                                        if (active) Modifier.background(
                                            Brush.horizontalGradient(BrandGradient)
                                        ) else Modifier
                                    )
                                    .clickable { store.setRoutingMode(m) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    m.shortTitle,
                                    color = if (active) Color(0xFF041024) else TextSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Сводка по режиму
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(mode.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Spacer(Modifier.height(2.dp))
                            Text(mode.subtitle, color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "$viaVpn",
                                color = AccentCyan,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 26.sp,
                                letterSpacing = (-0.5).sp
                            )
                            Text("из ${apps.size} приложений", color = TextMuted, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(StrokeColor)
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Brush.horizontalGradient(OnlineGradient))
                        )
                    }
                }
            }

            if (!hasUsage) {
                item { PermissionBanner(onOpen = { openUsageSettings(context) }) }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Поиск приложений", color = TextMuted) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary)
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentCyan.copy(alpha = 0.7f),
                        unfocusedBorderColor = StrokeColor,
                        focusedContainerColor = CardBg.copy(alpha = 0.85f),
                        unfocusedContainerColor = CardBg.copy(alpha = 0.85f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = AccentCyan
                    )
                )
            }

            // Пользователь может сам добавить любое приложение с телефона — с его оригинальной иконкой
            item {
                OutlinedButton(
                    onClick = { showPicker = true },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.40f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = AccentCyan.copy(alpha = 0.06f),
                        contentColor = TextPrimary
                    )
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Добавить своё приложение", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }

            if (selectable && selected.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        val shape = RoundedCornerShape(50)
                        Text(
                            "Сбросить выбор (${selected.size})",
                            color = AccentCyan,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            modifier = Modifier
                                .clip(shape)
                                .border(1.dp, AccentCyan.copy(alpha = 0.28f), shape)
                                .clickable { store.clearPackages() }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            if (loading) {
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = AccentCyan)
                    }
                }
            } else if (filtered.isEmpty()) {
                item {
                    Text(
                        if (apps.isEmpty()) "Список приложений пуст — разрешите доступ к статистике или добавьте приложение вручную."
                        else "Ничего не найдено",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                items(filtered, key = { it.packageName }) { app ->
                    AppRow(
                        app = app,
                        checked = app.packageName in selected,
                        enabled = selectable,
                        onToggle = { store.togglePackage(app.packageName) }
                    )
                }
            }
        }

        if (showPicker) {
            AddAppDialog(
                repo = repo,
                alreadyPinned = pinned,
                onPick = { pkg ->
                    store.pinPackage(pkg)
                    showPicker = false
                },
                onDismiss = { showPicker = false }
            )
        }
    }
}

/** Иконка приложения: оригинальная из системы, а если система её не отдала — буква на цветной плашке. */
@Composable
private fun AppIcon(app: AppInfo, size: Dp) {
    val icon = app.icon
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            modifier = Modifier.size(size).clip(RoundedCornerShape(12.dp))
        )
    } else {
        Box(
            Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(listOf(Accent.copy(alpha = 0.35f), AccentViolet.copy(alpha = 0.25f)))),
            contentAlignment = Alignment.Center
        ) {
            val letter = app.label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
            Text(letter, color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

@Composable
private fun AppRow(
    app: AppInfo,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        highlighted = checked && enabled,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app, 42.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    app.label,
                    color = if (enabled || checked) TextPrimary else TextSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                val rx = app.rxBytes
                val tx = app.txBytes
                Text(
                    if (rx > 0 || tx > 0) "↓ ${formatBytes(rx)}   ↑ ${formatBytes(tx)}" else app.packageName,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = { onToggle() },
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = AccentCyan,
                    checkedThumbColor = Color(0xFF041024),
                    uncheckedTrackColor = StrokeColor,
                    uncheckedThumbColor = TextMuted
                )
            )
        }
    }
}

/** Диалог выбора приложения с телефона: список приложений с оригинальными иконками и поиском. */
@Composable
private fun AddAppDialog(
    repo: AppTrafficRepository,
    alreadyPinned: Set<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var list by remember { mutableStateOf<List<AppInfo>?>(null) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        list = withContext(Dispatchers.IO) { repo.loadLaunchableApps() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        shape = RoundedCornerShape(28.dp),
        title = {
            Column {
                Text("Добавить приложение", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text("Возьмите иконку и название прямо с телефона", color = TextSecondary, fontSize = 12.sp)
            }
        },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Поиск", color = TextMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentCyan.copy(alpha = 0.7f),
                        unfocusedBorderColor = StrokeColor,
                        focusedContainerColor = CardBg,
                        unfocusedContainerColor = CardBg,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = AccentCyan
                    )
                )
                Spacer(Modifier.height(8.dp))

                val all = list
                when {
                    all == null -> Box(
                        Modifier.fillMaxWidth().height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = AccentCyan)
                    }
                    else -> {
                        val q = query.trim().lowercase()
                        val filtered = if (q.isEmpty()) all else all.filter {
                            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                        }
                        if (filtered.isEmpty()) {
                            Text(
                                "Ничего не найдено",
                                color = TextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(16.dp)
                            )
                        } else {
                            LazyColumn(
                                Modifier.heightIn(max = 360.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(filtered, key = { it.packageName }) { app ->
                                    val added = app.packageName in alreadyPinned
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { onPick(app.packageName) }
                                            .padding(horizontal = 8.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AppIcon(app, 36.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                app.label,
                                                color = TextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                app.packageName,
                                                color = TextSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (added) {
                                            Text("уже в списке", color = AccentCyan, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun PermissionBanner(onOpen: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Warning.copy(alpha = 0.10f))
            .border(1.dp, Warning.copy(alpha = 0.35f), shape)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = Warning, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "Нет доступа к статистике использования",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Чтобы видеть все приложения и их трафик, разрешите TeikerVPN доступ к «Статистике использования». Приложения с иконкой в лаунчере видны и без этого, а любое приложение можно добавить вручную.",
            color = TextSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onOpen,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Warning,
                contentColor = Color(0xFF1A1200)
            )
        ) {
            Text("Открыть настройки", fontWeight = FontWeight.ExtraBold)
        }
    }
}

private fun openUsageSettings(context: Context) {
    val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
