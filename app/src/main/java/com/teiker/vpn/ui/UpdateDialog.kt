package com.teiker.vpn.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.teiker.vpn.BuildConfig
import com.teiker.vpn.ui.theme.Accent
import com.teiker.vpn.ui.theme.CardBg
import com.teiker.vpn.ui.theme.Danger
import com.teiker.vpn.ui.theme.StrokeColor
import com.teiker.vpn.ui.theme.Success
import com.teiker.vpn.ui.theme.TextPrimary
import com.teiker.vpn.ui.theme.TextSecondary
import com.teiker.vpn.update.ApkInstaller
import com.teiker.vpn.update.UpdateManager
import com.teiker.vpn.update.UpdateState

/**
 * Все диалоги обновлений. Показываются поверх любого экрана:
 * доступно обновление → загрузка с прогрессом → разрешение на установку → системное подтверждение.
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
        is UpdateState.Available -> UpdateAvailableDialog(s, context)
        is UpdateState.Downloading -> UpdateDownloadingDialog(s)
        is UpdateState.NeedPermission -> UpdatePermissionDialog(context)
        is UpdateState.Installing -> UpdateInstallingDialog()
        is UpdateState.UpToDate -> if (s.manual) UpdateUpToDateDialog { UpdateManager.dismiss() }
        is UpdateState.Error -> UpdateErrorDialog(s.message, context)
        is UpdateState.Installed -> UpdateInstalledDialog { UpdateManager.dismiss() }
        UpdateState.Idle, UpdateState.Checking -> Unit
    }
}

@Composable
private fun UpdateAvailableDialog(s: UpdateState.Available, context: Context) {
    AlertDialog(
        onDismissRequest = { UpdateManager.skip(context, s.info) },
        containerColor = CardBg,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text(
                    "ДОСТУПНО ОБНОВЛЕНИЕ",
                    color = Accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "TeikerVPN ${s.info.version}",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        text = {
            Column(
                Modifier
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Сейчас установлена версия ${BuildConfig.VERSION_NAME}.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                if (s.info.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(s.info.notes, color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { UpdateManager.download(context, s.info) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
            ) {
                Text("Обновить", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = { UpdateManager.skip(context, s.info) }) {
                Text("Позже", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun UpdateDownloadingDialog(s: UpdateState.Downloading) {
    AlertDialog(
        onDismissRequest = { },
        containerColor = CardBg,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                "Загружаем ${s.info.version}",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                LinearProgressIndicator(
                    progress = { s.progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = Accent,
                    trackColor = StrokeColor
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "${s.progress}% из ${formatBytes(s.info.apkSize)}",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun UpdatePermissionDialog(context: Context) {
    AlertDialog(
        onDismissRequest = { UpdateManager.dismiss() },
        containerColor = CardBg,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                "Разрешите установку",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                "Android требует разрешить TeikerVPN установку обновлений: «Установка неизвестных приложений». Нажмите «Разрешить», включите переключатель и вернитесь в приложение — установка продолжится сама.",
                color = TextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        },
        confirmButton = {
            Button(
                onClick = { ApkInstaller.openPermissionSettings(context) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
            ) {
                Text("Разрешить", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = { UpdateManager.dismiss() }) {
                Text("Отмена", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun UpdateInstallingDialog() {
    AlertDialog(
        onDismissRequest = { UpdateManager.dismiss() },
        containerColor = CardBg,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                "Установка обновления",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                "Подтвердите установку в системном окне. После завершения приложение обновится автоматически.",
                color = TextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        },
        confirmButton = {}
    )
}

@Composable
private fun UpdateUpToDateDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text("Обновлений нет", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Text(
                "Установлена последняя версия — ${BuildConfig.VERSION_NAME}.",
                color = TextSecondary,
                fontSize = 13.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
            ) {
                Text("Ок", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun UpdateErrorDialog(message: String, context: Context) {
    AlertDialog(
        onDismissRequest = { UpdateManager.dismiss() },
        containerColor = CardBg,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text("Не удалось обновить", color = Danger, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Text(message, color = TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
        },
        confirmButton = {
            Button(
                onClick = { UpdateManager.check(context, manual = true) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
            ) {
                Text("Повторить", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = { UpdateManager.dismiss() }) {
                Text("Закрыть", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun UpdateInstalledDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text("Обновление установлено", color = Success, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Text(
                "Откройте приложение заново, чтобы использовать новую версию.",
                color = TextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
            ) {
                Text("Ок", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
