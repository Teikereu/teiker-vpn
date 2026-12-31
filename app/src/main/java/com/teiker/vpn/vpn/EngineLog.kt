package com.teiker.vpn.vpn

import android.content.Context
import java.io.File

/**
 * Журнал ядра Xray и самого приложения для диагностики прямо на устройстве.
 *
 * Пишем в два файла во внутреннем каталоге приложения:
 *  - `teiker.log` — наши сообщения (запуск, ошибки старта, события ядра);
 *  - `xray-error.log` — файл ошибок самого ядра Xray (поле log.error в конфиге).
 *
 * Хвост обоих файлов показывается на главной карточкой «Журнал ядра».
 */
object EngineLog {

    private const val TAG = "EngineLog"
    private const val FILE_NAME = "teiker.log"
    private const val XRAY_ERROR_FILE = "xray-error.log"
    private const val MAX_BYTES = 128 * 1024L
    private const val KEEP_CHARS = 64 * 1024

    fun file(context: Context): File = File(context.applicationContext.filesDir, FILE_NAME)

    fun xrayErrorFile(context: Context): File = File(context.applicationContext.filesDir, XRAY_ERROR_FILE)

    /** Начинает новую сессию журнала: добавляет заголовок и очищает файл ошибок Xray. */
    fun startSession(context: Context, header: String) {
        synchronized(this) {
            runCatching {
                val f = file(context)
                if (f.exists() && f.length() > MAX_BYTES) {
                    f.writeText(f.readText().takeLast(KEEP_CHARS))
                }
                f.appendText("\n" + header + "\n")
                xrayErrorFile(context).writeText("")
            }
        }
    }

    fun append(context: Context, line: String) {
        if (line.isBlank()) return
        synchronized(this) {
            runCatching {
                val f = file(context)
                if (f.exists() && f.length() > MAX_BYTES) {
                    val tail = f.readText().takeLast(KEEP_CHARS)
                    f.writeText(tail)
                }
                f.appendText(line + "\n")
            }
        }
    }

    /** Последние [maxChars] символов журнала (наш лог + ошибки Xray). */
    fun read(context: Context, maxChars: Int = 6000): String {
        val main = readTail(file(context), maxChars)
        val xray = readTail(xrayErrorFile(context), maxChars / 2)
        val merged = buildString {
            if (main.isNotBlank()) append(main)
            if (xray.isNotBlank()) {
                if (isNotEmpty()) append("\n--- Xray ---\n")
                append(xray)
            }
        }
        return if (merged.length > maxChars) merged.takeLast(maxChars) else merged
    }

    private fun readTail(f: File, maxChars: Int): String {
        if (!f.exists()) return ""
        return runCatching {
            val text = f.readText()
            if (text.length > maxChars) text.takeLast(maxChars) else text
        }.getOrDefault("")
    }
}
