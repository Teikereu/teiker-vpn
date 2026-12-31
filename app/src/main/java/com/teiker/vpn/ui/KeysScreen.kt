package com.teiker.vpn.ui

import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teiker.vpn.data.KeyParser
import com.teiker.vpn.data.PingManager
import com.teiker.vpn.data.PingState
import com.teiker.vpn.data.ProfileStore
import com.teiker.vpn.data.SubscriptionFetcher
import com.teiker.vpn.data.SubscriptionParser
import com.teiker.vpn.data.VpnProfile
import com.teiker.vpn.ui.theme.Accent
import com.teiker.vpn.ui.theme.AccentCyan
import com.teiker.vpn.ui.theme.CardBg
import com.teiker.vpn.ui.theme.Danger
import com.teiker.vpn.ui.theme.StrokeColor
import com.teiker.vpn.ui.theme.Success
import com.teiker.vpn.ui.theme.TextPrimary
import com.teiker.vpn.ui.theme.TextSecondary
import com.teiker.vpn.ui.theme.Warning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun KeysScreen() {
    val context = LocalContext.current
    val store = remember { ProfileStore.get(context) }
    val profiles by store.profiles.collectAsState()
    val selectedId by store.selectedProfileId.collectAsState()
    val pings by PingManager.results.collectAsState()

    var input by rememberSaveable { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var announce by remember { mutableStateOf<String?>(null) }
    var subUrl by remember { mutableStateOf(SubscriptionFetcher.lastUrl(context)) }
    val scope = rememberCoroutineScope()

    fun report(message: String, error: Boolean = false) {
        status = message
        statusIsError = error
    }

    /** Перезагружает сохранённую подписку и обновляет параметры серверов (сохраняя выбранный ключ). */
    fun refreshSubscription() {
        val url = subUrl ?: return
        if (busy) return
        busy = true
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val resp = SubscriptionFetcher.fetch(context, url)
                    resp to SubscriptionParser.parse(resp.body)
                }
            }
            result.onSuccess { pair ->
                val resp = pair.first
                val parsed = pair.second
                announce = resp.announce?.takeIf { it.isNotBlank() }
                if (parsed.profiles.isNotEmpty()) {
                    store.mergeProfiles(parsed.profiles)
                    report("Подписка обновлена: серверов ${parsed.profiles.size}")
                    PingManager.pingAll(store.profiles.value)
                } else {
                    val details = ArrayList<String>()
                    details.addAll(parsed.notices)
                    if (resp.hwidMaxDevicesReached) details.add("Достигнут лимит устройств — удалите старое устройство в боте сервиса")
                    if (resp.hwidNotSupported) details.add("Панель не приняла приложение (HWID)")
                    report(details.distinct().joinToString(". ").ifBlank { "В подписке не найдено серверов" }, true)
                }
            }.onFailure { e ->
                report("Не удалось обновить подписку: ${e.message ?: "сеть недоступна"}", true)
            }
            busy = false
        }
    }

    fun importText(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) {
            report("Вставьте ключ или ссылку на подписку", true)
            return
        }

        // Ссылка на подписку — загружаем в фоне.
        if (text.startsWith("http://", ignoreCase = true) || text.startsWith("https://", ignoreCase = true)) {
            if (!text.startsWith("https://", ignoreCase = true)) {
                report("Подписка должна быть по https-ссылке", true)
                return
            }
            busy = true
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val resp = SubscriptionFetcher.fetch(context, text)
                        resp to SubscriptionParser.parse(resp.body)
                    }
                }
                result.onSuccess { pair ->
                    val resp = pair.first
                    val parsed = pair.second
                    announce = resp.announce?.takeIf { it.isNotBlank() }

                    if (parsed.profiles.isNotEmpty()) {
                        SubscriptionFetcher.rememberUrl(context, text)
                        subUrl = text
                        val changed = store.mergeProfiles(parsed.profiles)
                        val parts = ArrayList<String>()
                        parts.add("Из подписки серверов: $changed")
                        if (parsed.notices.isNotEmpty()) parts.add(parsed.notices.joinToString(" · "))
                        report(parts.joinToString(". "))
                        input = ""
                        // Сразу проверяем пинг всех серверов списка.
                        PingManager.pingAll(store.profiles.value)
                    } else {
                        val details = ArrayList<String>()
                        details.addAll(parsed.notices)
                        if (resp.hwidMaxDevicesReached) details.add("Достигнут лимит устройств — удалите старое устройство в боте сервиса")
                        if (resp.hwidNotSupported) details.add("Панель не приняла приложение (HWID)")
                        report(details.distinct().joinToString(". ").ifBlank { "В подписке не найдено серверов" }, true)
                    }
                }.onFailure { e ->
                    report("Не удалось загрузить подписку: ${e.message ?: "сеть недоступна"}", true)
                }
                busy = false
            }
            return
        }

        val parsed = runCatching { KeyParser.parse(text) }.getOrDefault(emptyList())
        if (parsed.isEmpty()) {
            report("Ключ не распознан. Поддерживаются vless://, vmess://, trojan://, ss://", true)
            return
        }
        val added = store.addProfiles(parsed)
        report(
            if (added.isEmpty()) "Такой ключ уже есть в списке"
            else "Добавлено ключей: ${added.size}"
        )
        if (added.isNotEmpty()) {
            input = ""
            PingManager.pingAll(store.profiles.value)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column {
                Text(
                    "Ключи",
                    color = TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Вставьте ключ vless://, vmess://, trojan://, ss:// или https-ссылку на подписку — разберём его сами.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 6,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = TextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                ),
                placeholder = {
                    Text("vless://uuid@host:443?…  или  https://…/sub", color = TextSecondary, fontSize = 13.sp)
                },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Accent,
                    unfocusedBorderColor = StrokeColor,
                    focusedContainerColor = CardBg,
                    unfocusedContainerColor = CardBg,
                    cursorColor = Accent,
                    focusedPlaceholderColor = TextSecondary,
                    unfocusedPlaceholderColor = TextSecondary
                )
            )
        }

        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { importText(input) },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (busy) "Загрузка…" else "Добавить", fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = {
                        val clip = readClipboard(context)
                        if (clip.isNullOrBlank()) report("Буфер обмена пуст", true)
                        else importText(clip)
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Из буфера", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (!subUrl.isNullOrBlank()) {
            item {
                TextButton(onClick = { refreshSubscription() }, enabled = !busy) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Обновить подписку", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        if (!status.isNullOrBlank()) {
            item {
                Text(
                    text = status.orEmpty(),
                    color = if (statusIsError) Danger else Success,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 18.sp
                )
            }
        }

        // Объявление от панели подписки (заголовок Announce)
        if (!announce.isNullOrBlank()) {
            item {
                val shape = RoundedCornerShape(16.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(Accent.copy(alpha = 0.10f))
                        .border(1.dp, Accent.copy(alpha = 0.30f), shape)
                        .padding(14.dp)
                ) {
                    Text(
                        announce.orEmpty(),
                        color = TextPrimary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "СОХРАНЁННЫЕ КЛЮЧИ · ${profiles.size}",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
                if (profiles.isNotEmpty()) {
                    TextButton(onClick = { PingManager.pingAll(profiles) }) {
                        Icon(
                            Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = Accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Проверить пинг", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        if (profiles.isEmpty()) {
            item {
                val shape = RoundedCornerShape(16.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(CardBg)
                        .border(1.dp, StrokeColor, shape)
                        .padding(20.dp)
                ) {
                    Text(
                        "Пока пусто. Добавьте первый ключ или подписку — серверы появятся здесь списком с названиями стран и городов.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        } else {
            items(profiles, key = { it.id }) { profile ->
                ProfileRow(
                    profile = profile,
                    selected = profile.id == selectedId,
                    ping = pings[profile.id],
                    onPing = { PingManager.pingOne(profile) },
                    onSelect = { store.selectProfile(profile.id) },
                    onDelete = {
                        store.removeProfile(profile.id)
                        PingManager.clear(profile.id)
                    }
                )
            }
        }
    }
}

@Composable
private fun ProfileRow(
    profile: VpnProfile,
    selected: Boolean,
    ping: PingState?,
    onPing: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CardBg)
            .border(1.dp, if (selected) Accent.copy(alpha = 0.7f) else StrokeColor, shape)
            .padding(start = 6.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onSelect,
            colors = RadioButtonDefaults.colors(
                selectedColor = Accent,
                unselectedColor = TextSecondary
            )
        )
        Column(Modifier.weight(1f).padding(vertical = 2.dp)) {
            Text(
                profile.name,
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "${profile.protocol.title} · ${profile.endpoint} · ${profile.transport}/${profile.security}",
                color = TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(6.dp))
        PingBadge(ping, onPing)
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Rounded.DeleteOutline,
                contentDescription = "Удалить ключ",
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Бейдж пинга сервера: «пинг» — ещё не проверяли, «…» — проверяется, «42 мс» / «нет ответа». Тап — перепроверить. */
@Composable
private fun PingBadge(ping: PingState?, onClick: () -> Unit) {
    val label: String
    val tint: Color
    when (ping) {
        null -> {
            label = "пинг"
            tint = TextSecondary
        }
        is PingState.Testing -> {
            label = "…"
            tint = TextSecondary
        }
        is PingState.Ok -> {
            label = "${ping.ms} мс"
            tint = when {
                ping.ms < 120 -> Success
                ping.ms < 350 -> Warning
                else -> Danger
            }
        }
        is PingState.Failed -> {
            label = "нет ответа"
            tint = Danger
        }
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Suppress("DEPRECATION")
private fun readClipboard(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}
