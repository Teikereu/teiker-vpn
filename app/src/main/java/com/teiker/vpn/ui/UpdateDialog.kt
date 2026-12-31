package com.teiker.vpn.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.teiker.vpn.BuildConfig
import com.teiker.vpn.ui.theme.AccentCyan
import com.teiker.vpn.ui.theme.AccentViolet
import com.teiker.vpn.ui.theme.BrandGradient
import com.teiker.vpn.ui.theme.CardBg
import com.teiker.vpn.ui.theme.Danger
import com.teiker.vpn.ui.theme.FestiveGradient
import com.teiker.vpn.ui.theme.Gold
import com.teiker.vpn.ui.theme.StrokeColor
import com.teiker.vpn.ui.theme.StrokeSoft
import com.teiker.vpn.ui.theme.TextMuted
import com.teiker.vpn.ui.theme.TextPrimary
import com.teiker.vpn.ui.theme.TextSecondary
import com.teiker.vpn.update.ApkInstaller
import com.teiker.vpn.update.UpdateManager
import com.teiker.vpn.update.UpdateState

/**
 * Все окна обновлений. Показываются поверх любого экрана:
 * доступно обновление → загрузка с прогрессом → разрешение на установку → системное подтверждение.
 *
 * Окна собственные (Dialog с usePlatformDefaultWidth = false), а не системный AlertDialog:
 * единая стеклянная карточка с золотой новогодней рамкой, шапкой «Что нового», прокручиваемым
 * списком изменений (заголовки и пункты с маркерами, **жирный** текст) и крупными кнопками.
 */
@Composable
fun UpdateDialogs() {
    val context = LocalContext.current
    val state by UpdateManager.state.collectAsState()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) UpdateManager.installAfterPermission(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    when (val s = state) {
        // Фоновая находка (manual = false) показывается компактной плашкой UpdateBanner,
        // окно «Что нового» открывается по тапу на плашку или при ручной проверке.
        is UpdateState.Available -> if (s.manual) AvailableDialog(s, context)
        is UpdateState.Downloading -> DownloadingDialog(s)
        is UpdateState.NeedPermission -> PermissionDialog(context)
        is UpdateState.Installing -> InstallingDialog()
        is UpdateState.UpToDate -> if (s.manual) UpToDateDialog { UpdateManager.dismiss() }
        is UpdateState.Error -> ErrorDialog(s.message, context)
        is UpdateState.Installed -> InstalledDialog(context) { UpdateManager.dismiss() }
        UpdateState.Idle, UpdateState.Checking -> Unit
    }
}

/**
 * Компактная плашка «Вышло новое обновление» — показывается при фоновой проверке и не
 * перекрывает экран. Тап открывает окно «Что нового»; крестик — откладывает эту версию.
 */
@Composable
fun UpdateBanner(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by UpdateManager.state.collectAsState()
    val s = state as? UpdateState.Available ?: return
    if (s.manual) return

    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF14203F), Color(0xFF0C1428))))
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(Gold.copy(alpha = 0.75f), AccentCyan.copy(alpha = 0.45f), AccentViolet.copy(alpha = 0.7f))
                ),
                shape
            )
            .clickable { UpdateManager.openDetails() }
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(listOf(Gold.copy(alpha = 0.30f), AccentViolet.copy(alpha = 0.24f))))
                .border(1.dp, Gold.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Star, contentDescription = null, tint = Gold, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Вышло новое обновление",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "TeikerVPN ${s.info.version} · нажмите, чтобы посмотреть",
                color = TextSecondary,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable { UpdateManager.skip(context, s.info) },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "Скрыть", tint = TextMuted, modifier = Modifier.size(18.dp))
        }
    }
}

// ---------- Каркас окна ----------

@Composable
private fun TeikerDialog(
    onDismissRequest: () -> Unit,
    dismissable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = { if (dismissable) onDismissRequest() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val shape = RoundedCornerShape(30.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF121C3A), Color(0xFF0A1022), Color(0xFF070B18))
                    )
                )
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            Gold.copy(alpha = 0.85f),
                            AccentCyan.copy(alpha = 0.45f),
                            AccentViolet.copy(alpha = 0.85f)
                        )
                    ),
                    shape
                )
                .padding(horizontal = 20.dp, vertical = 22.dp),
            content = content
        )
    }
}

@Composable
private fun DialogHeader(kicker: String, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Gold.copy(alpha = 0.28f), AccentViolet.copy(alpha = 0.24f))
                    )
                )
                .border(1.dp, Gold.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            BrandMark(36.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Star, contentDescription = null, tint = Gold, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    kicker.uppercase(),
                    color = Gold,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                title,
                style = TextStyle(
                    brush = Brush.linearGradient(BrandGradient),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DialogDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(Color.Transparent, Gold.copy(alpha = 0.5f), AccentCyan.copy(alpha = 0.5f), Color.Transparent)
                )
            )
    )
}

@Composable
private fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .height(54.dp)
            .clip(shape)
            .background(CardBg.copy(alpha = 0.7f))
            .border(1.dp, StrokeSoft, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = TextSecondary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
    }
}

// ---------- «Что нового» ----------

private sealed interface Note {
    data class Heading(val text: String) : Note
    data class Bullet(val text: String) : Note
    data class Paragraph(val text: String) : Note
}

/** Разбирает заметки релиза (Markdown-подобный текст GitHub) в список заголовков, пунктов и абзацев. */
private fun parseNotes(raw: String): List<Note> {
    val out = ArrayList<Note>()
    for (rawLine in raw.lineSequence()) {
        val t = rawLine.trim()
        if (t.isEmpty()) continue
        when {
            t.startsWith("#") -> out.add(Note.Heading(t.trimStart('#').trim()))
            t.startsWith("- ") || t.startsWith("* ") || t.startsWith("• ") ->
                out.add(Note.Bullet(t.substring(2).trim()))
            else -> out.add(Note.Paragraph(t))
        }
        if (out.size >= 80) break
    }
    return out
}

/** Лёгкая разметка внутри строки: **жирный** текст и удаление `кода`. */
private fun markdownBold(raw: String): AnnotatedString = buildAnnotatedString {
    val clean = raw.replace("`", "")
    clean.split("**").forEachIndexed { index, part ->
        if (index % 2 == 1) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = TextPrimary)) { append(part) }
        } else {
            append(part)
        }
    }
}

@Composable
private fun AvailableDialog(s: UpdateState.Available, context: Context) {
    val notes = remember(s.info.notes) { parseNotes(s.info.notes) }

    TeikerDialog(onDismissRequest = { UpdateManager.skip(context, s.info) }) {
        DialogHeader(kicker = "Что нового", title = "TeikerVPN ${s.info.version}")

        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Pill("v${BuildConfig.VERSION_NAME} → v${s.info.version}", Gold, icon = Icons.Rounded.Star)
            if (s.info.apkSize > 0) Pill(formatBytes(s.info.apkSize), AccentCyan)
        }

        Spacer(Modifier.height(14.dp))
        DialogDivider()
        Spacer(Modifier.height(12.dp))

        if (notes.isEmpty()) {
            Text(
                "Установлена версия ${BuildConfig.VERSION_NAME}. В новой версии — улучшения стабильности и дизайна.",
                color = TextSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                notes.forEach { item ->
                    when (item) {
                        is Note.Heading -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Star, contentDescription = null, tint = Gold, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(item.text, color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        is Note.Bullet -> Row(verticalAlignment = Alignment.Top) {
                            Box(
                                Modifier
                                    .padding(top = 7.dp)
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(Gold, AccentCyan)))
                            )
                            Spacer(Modifier.width(9.dp))
                            Text(
                                markdownBold(item.text),
                                color = TextPrimary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                        }
                        is Note.Paragraph -> Text(
                            markdownBold(item.text),
                            color = TextSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GhostButton("Позже", { UpdateManager.skip(context, s.info) }, Modifier.width(102.dp))
            GradientButton(
                text = "Обновить",
                onClick = { UpdateManager.download(context, s.info) },
                icon = Icons.Rounded.Download,
                modifier = Modifier.weight(1f),
                height = 54.dp
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Скачается APK с GitHub и установится поверх текущей версии — ключи и подписка сохранятся. Если Android покажет окно Google Play Защита о проверке приложения — нажмите «Проверить».",
            color = TextMuted,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun DownloadingDialog(s: UpdateState.Downloading) {
    TeikerDialog(onDismissRequest = {}, dismissable = false) {
        DialogHeader(kicker = "Обновление", title = "Загружаем ${s.info.version}")
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "${s.progress}%",
                style = TextStyle(
                    brush = Brush.horizontalGradient(FestiveGradient),
                    fontSize = 38.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-1).sp
                )
            )
            Text("из ${formatBytes(s.info.apkSize)}", color = TextSecondary, fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(50))
                .background(StrokeColor)
        ) {
            Box(
                Modifier
                    .fillMaxWidth((s.progress / 100f).coerceIn(0f, 1f))
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(FestiveGradient))
            )
        }
        Spacer(Modifier.height(10.dp))
        Text("Загрузка с GitHub Releases…", color = TextMuted, fontSize = 12.sp)
    }
}

@Composable
private fun PermissionDialog(context: Context) {
    TeikerDialog(onDismissRequest = { UpdateManager.dismiss() }) {
        DialogHeader(kicker = "Разрешение", title = "Разрешите установку")
        Spacer(Modifier.height(14.dp))
        Text(
            "Android требует разрешить TeikerVPN установку обновлений: «Установка неизвестных приложений». Нажмите «Разрешить», включите переключатель и вернитесь в приложение — установка продолжится сама.",
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GhostButton("Отмена", { UpdateManager.dismiss() }, Modifier.width(102.dp))
            GradientButton(
                text = "Разрешить",
                onClick = { ApkInstaller.openPermissionSettings(context) },
                modifier = Modifier.weight(1f),
                height = 54.dp
            )
        }
    }
}

@Composable
private fun InstallingDialog() {
    TeikerDialog(onDismissRequest = { UpdateManager.dismiss() }) {
        DialogHeader(kicker = "Установка", title = "Установка обновления")
        Spacer(Modifier.height(14.dp))
        Text(
            "Подтвердите установку в системном окне. После завершения приложение обновится автоматически.",
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        Spacer(Modifier.height(14.dp))
        // Пояснение про системное окно Google Play Защиты: его нельзя отключить из приложения,
        // но пользователю важно знать, что это стандартная проверка Android, а не ошибка.
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Gold.copy(alpha = 0.10f))
                .border(1.dp, Gold.copy(alpha = 0.35f), shape)
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Star, contentDescription = null, tint = Gold, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Если появилось окно Google Play Защита",
                    color = Gold,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "«Рекомендуется проверка приложения» — это стандартная системная проверка Android для приложений не из Play Маркета, а не ошибка TeikerVPN. Нажмите «Проверить» (после проверки — «Всё равно установить»), и установка продолжится. Чтобы окно больше не появлялось: Play Маркет → профиль → Play Защита → шестерёнка → выключить «Сканировать приложения Play Защитой».",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun UpToDateDialog(onDismiss: () -> Unit) {
    TeikerDialog(onDismissRequest = onDismiss) {
        DialogHeader(kicker = "Проверка", title = "Обновлений нет")
        Spacer(Modifier.height(14.dp))
        Text(
            "Установлена последняя версия — ${BuildConfig.VERSION_NAME}.",
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        Spacer(Modifier.height(18.dp))
        GradientButton(
            text = "Отлично",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Rounded.Star,
            height = 54.dp
        )
    }
}

@Composable
private fun ErrorDialog(message: String, context: Context) {
    TeikerDialog(onDismissRequest = { UpdateManager.dismiss() }) {
        DialogHeader(kicker = "Ошибка", title = "Не удалось обновить")
        Spacer(Modifier.height(14.dp))
        Text(message, color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GhostButton("Закрыть", { UpdateManager.dismiss() }, Modifier.width(102.dp))
            GradientButton(
                text = "Повторить",
                onClick = { UpdateManager.check(context, manual = true) },
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Download,
                height = 54.dp
            )
        }
    }
}

@Composable
private fun InstalledDialog(context: Context, onDismiss: () -> Unit) {
    TeikerDialog(onDismissRequest = onDismiss) {
        DialogHeader(kicker = "Готово", title = "Обновление установлено")
        Spacer(Modifier.height(14.dp))
        Text(
            "Чтобы открыть новую версию, перезапустите приложение — оно закроется и откроется заново с обновлённым TeikerVPN.",
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GhostButton("Позже", onDismiss, Modifier.width(102.dp))
            GradientButton(
                text = "Перезапустить",
                onClick = { restartApp(context) },
                icon = Icons.Rounded.Refresh,
                modifier = Modifier.weight(1f),
                height = 54.dp
            )
        }
    }
}

/** Настоящий перезапуск: открываем главный экран заново и завершаем старый процесс. */
private fun restartApp(context: Context) {
    val app = context.applicationContext
    val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)?.apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
    if (launch != null) {
        runCatching { app.startActivity(launch) }
    }
    android.os.Process.killProcess(android.os.Process.myPid())
    Runtime.getRuntime().exit(0)
}
