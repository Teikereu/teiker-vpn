package com.teiker.vpn.update

import android.content.Context
import com.teiker.vpn.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val manual: Boolean) : UpdateState
    /** manual = false — фоновая проверка: показываем компактную плашку; manual = true — открываем окно «Что нового». */
    data class Available(val info: UpdateInfo, val manual: Boolean = false) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Int) : UpdateState
    data class NeedPermission(val info: UpdateInfo, val apk: File) : UpdateState
    data class Installing(val info: UpdateInfo) : UpdateState
    data object Installed : UpdateState
    data class Error(val message: String) : UpdateState
}

/**
 * Проверка обновлений через GitHub Releases и установка APK.
 * Жизненный цикл: Idle → Checking → Available → Downloading → Installing → Installed.
 */
object UpdateManager {

    private const val PREFS = "teiker_updates"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_SKIPPED_VERSION = "skipped_version"

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Тихая фоновая проверка при запуске: не чаще раза в AUTO_CHECK_INTERVAL_MS. */
    fun checkIfDue(context: Context) {
        val app = context.applicationContext
        if (!UpdateConfig.isConfigured) return
        val now = System.currentTimeMillis()
        val last = prefs(app).getLong(KEY_LAST_CHECK, 0L)
        if (now - last < UpdateConfig.AUTO_CHECK_INTERVAL_MS) return
        check(app, manual = false)
    }

    /** Ручная (manual = true) или фоновая проверка. */
    fun check(context: Context, manual: Boolean) {
        val app = context.applicationContext
        if (!UpdateConfig.isConfigured) {
            if (manual) _state.value = UpdateState.Error("Не указаны владелец и репозиторий в UpdateConfig.kt")
            return
        }
        val current = _state.value
        if (current is UpdateState.Checking || current is UpdateState.Downloading || current is UpdateState.Installing) return

        _state.value = UpdateState.Checking
        scope.launch {
            try {
                val info = withContext(Dispatchers.IO) { UpdateChecker.fetchLatest() }
                val p = prefs(app)
                p.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
                val skipped = p.getString(KEY_SKIPPED_VERSION, null)
                when {
                    !isVersionNewer(info.version, BuildConfig.VERSION_NAME) ->
                        _state.value = UpdateState.UpToDate(manual)
                    !manual && skipped == info.version ->
                        _state.value = UpdateState.Idle
                    else ->
                        _state.value = UpdateState.Available(info, manual)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _state.value = if (manual) UpdateState.Error(t.message ?: "Не удалось проверить обновления")
                else UpdateState.Idle
            }
        }
    }

    /** Пользователь нажал «Позже» — эту версию больше не предлагаем до выхода следующей. */
    fun skip(context: Context, info: UpdateInfo) {
        prefs(context).edit().putString(KEY_SKIPPED_VERSION, info.version).apply()
        _state.value = UpdateState.Idle
    }

    fun dismiss() {
        _state.value = UpdateState.Idle
    }

    /** Тап по плашке «Вышло новое обновление» — открываем окно «Что нового» с этим релизом. */
    fun openDetails() {
        val cur = _state.value
        if (cur is UpdateState.Available && !cur.manual) {
            _state.value = cur.copy(manual = true)
        }
    }

    fun download(context: Context, info: UpdateInfo) {
        val app = context.applicationContext
        _state.value = UpdateState.Downloading(info, 0)
        scope.launch {
            try {
                val apk = withContext(Dispatchers.IO) {
                    downloadApk(app, info) { percent ->
                        _state.value = UpdateState.Downloading(info, percent)
                    }
                }
                startInstall(app, info, apk)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _state.value = UpdateState.Error("Не удалось скачать обновление: ${t.message ?: "ошибка сети"}")
            }
        }
    }

    /** Вызывается при возврате в приложение после выдачи разрешения «Установка неизвестных приложений». */
    fun installAfterPermission(context: Context) {
        val current = _state.value
        if (current is UpdateState.NeedPermission && ApkInstaller.canInstall(context)) {
            startInstall(context.applicationContext, current.info, current.apk)
        }
    }

    private fun startInstall(app: Context, info: UpdateInfo, apk: File) {
        if (!ApkInstaller.canInstall(app)) {
            _state.value = UpdateState.NeedPermission(info, apk)
            return
        }
        _state.value = UpdateState.Installing(info)
        if (!ApkInstaller.install(app, apk)) {
            _state.value = UpdateState.Error("Не удалось запустить установку обновления")
        }
    }

    internal fun onInstalled(context: Context) {
        val app = context.applicationContext
        // После установки обновления система сама перезапускает процесс приложения, чтобы
        // доставить этот broadcast (и потом пользователь открывает уже новую версию).
        // Если процесс уже работает на новой версии — окно «Перезапустите» не нужно вовсе.
        val installedVersion = runCatching {
            app.packageManager.getPackageInfo(app.packageName, 0).versionName
        }.getOrNull() ?: BuildConfig.VERSION_NAME
        _state.value = if (installedVersion == BuildConfig.VERSION_NAME) {
            UpdateState.Idle
        } else {
            // Старый процесс всё ещё жив с прежней версией — предложим реальный перезапуск.
            UpdateState.Installed
        }
    }

    internal fun onInstallFailed(message: String) {
        _state.value = UpdateState.Error("Установка не удалась: $message")
    }

    private suspend fun downloadApk(app: Context, info: UpdateInfo, onProgress: (Int) -> Unit): File {
        val dir = File(app.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "teiker-${info.version}.apk")
        val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "teiker-android")
            setRequestProperty("Accept", "application/octet-stream")
        }
        try {
            conn.connect()
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            val total = if (info.apkSize > 0) info.apkSize else conn.contentLengthLong
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    var lastPercent = -1
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        done += read
                        if (total > 0) {
                            val percent = ((done * 100) / total).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (file.length() <= 0L) throw IOException("сервер вернул пустой файл")
        return file
    }
}
