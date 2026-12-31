package com.teiker.vpn.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teiker.vpn.BuildConfig
import com.teiker.vpn.TeikerApp
import com.teiker.vpn.ui.theme.Accent
import com.teiker.vpn.ui.theme.AccentCyan
import com.teiker.vpn.ui.theme.Danger
import com.teiker.vpn.ui.theme.StrokeColor
import com.teiker.vpn.ui.theme.TextMuted
import com.teiker.vpn.ui.theme.TextPrimary
import com.teiker.vpn.ui.theme.TextSecondary
import com.teiker.vpn.update.UpdateManager
import com.teiker.vpn.vpn.EngineLog
import kotlinx.coroutines.delay
import java.io.File

/**
 * Экран «Настройки»: обновления, журнал ядра (перенесён с главной) и диагностика.
 */
@Composable
fun SettingsScreen() {
    val context = LocalContext.current

    var logText by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            logText = EngineLog.read(context, 8000)
            delay(2000)
        }
    }

    var crashText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val file = File(context.filesDir, TeikerApp.CRASH_FILE)
        if (file.exists()) {
            crashText = runCatching { file.readText().take(1200) }.getOrNull()
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(14.dp))

        Text(
            "Настройки",
            color = TextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.6).sp
        )
        Spacer(Modifier.height(3.dp))
        Text(
            "Обновления, журнал ядра и диагностика",
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )

        // ---------- Обновления ----------
        Spacer(Modifier.height(16.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionLabel("Обновления")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "TeikerVPN ${BuildConfig.VERSION_NAME}",
                        color = TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Приложение само проверяет GitHub Releases при запуске (не чаще раза в 6 часов) и показывает плашку, если вышла новая версия.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
                Spacer(Modifier.width(10.dp))
                Pill("v${BuildConfig.VERSION_NAME}", AccentCyan)
            }
            Spacer(Modifier.height(14.dp))
            GradientButton(
                text = "Проверить обновления",
                onClick = { UpdateManager.check(context, manual = true) },
                icon = Icons.Rounded.Refresh,
                modifier = Modifier.fillMaxWidth(),
                height = 50.dp
            )
        }

        // ---------- Журнал ядра ----------
        Spacer(Modifier.height(12.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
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
                        .background(AccentCyan.copy(alpha = 0.10f))
                        .border(1.dp, AccentCyan.copy(alpha = 0.28f), RoundedCornerShape(50))
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("TeikerVPN log", logText))
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Скопировать", color = AccentCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(10.dp))
            if (logText.isBlank()) {
                Text(
                    "Журнал пуст. Подключитесь — здесь появится запуск ядра Xray, конфиг подписки и проверка туннеля.",
                    color = TextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                )
            } else {
                Text(
                    text = logText,
                    color = TextSecondary,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState())
                )
            }
        }

        // ---------- Прошлый сбой ----------
        if (!crashText.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Прошлый запуск завершился ошибкой",
                        color = Danger,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Очистить",
                        color = Accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                crashText = null
                                runCatching { File(context.filesDir, TeikerApp.CRASH_FILE).delete() }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = crashText.orEmpty(),
                    color = TextSecondary,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 20,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // ---------- Google Play Защита ----------
        Spacer(Modifier.height(12.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(16.dp)
        ) {
            SectionLabel("Google Play Защита")
            Spacer(Modifier.height(6.dp))
            Text(
                "При установке обновления Android может показать окно Play Защиты «Рекомендуется проверка приложения» — это системная проверка для APK не из Play Маркета, и отключить её из кода приложения нельзя. Чтобы окно не мешало, отключите сканирование вручную: Google Play → профиль → Play Защита → шестерёнка → выключить «Сканировать приложения Play Защитой».",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(12.dp))
            GradientButton(
                text = "Открыть Play Защиту",
                onClick = { openPlayProtectSettings(context) },
                modifier = Modifier.fillMaxWidth(),
                height = 50.dp
            )
        }

        // ---------- О приложении ----------
        Spacer(Modifier.height(12.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(16.dp)
        ) {
            SectionLabel("О приложении")
            Spacer(Modifier.height(6.dp))
            Text(
                "TeikerVPN ${BuildConfig.VERSION_NAME} · ядро Xray-core",
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Приватный туннель для Android. Обновления приходят из GitHub Releases — при их установке Android может показать окно Google Play Защита, это стандартная проверка для приложений не из Play Маркета.",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Ключи и подписка хранятся только на этом устройстве.",
                color = TextMuted,
                fontSize = 11.5.sp
            )
        }

        Spacer(Modifier.height(20.dp))
    }
}

/** Открывает настройки Google Play Защиты; если экран недоступен — запасные варианты. */
private fun openPlayProtectSettings(context: Context) {
    val app = context.applicationContext
    val attempts = listOf(
        Intent().setComponent(
            ComponentName(
                "com.google.android.gms",
                "com.google.android.gms.security.settings.VerifyAppsSettingsActivity"
            )
        ),
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.gms")),
        Intent(Settings.ACTION_SECURITY_SETTINGS)
    )
    for (raw in attempts) {
        val intent = Intent(raw).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            app.startActivity(intent)
            return
        } catch (_: Throwable) {
            // пробуем следующий вариант
        }
    }
}
