package com.teiker.vpn.vpn

import android.content.Context
import android.util.Log
import io.nekohasekai.libbox.CommandClient
import io.nekohasekai.libbox.CommandClientHandler
import io.nekohasekai.libbox.CommandClientOptions
import io.nekohasekai.libbox.ConnectionEvents
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.LogEntry
import io.nekohasekai.libbox.LogIterator
import io.nekohasekai.libbox.OutboundGroupIterator
import io.nekohasekai.libbox.OutboundGroupItemIterator
import io.nekohasekai.libbox.StatusMessage
import io.nekohasekai.libbox.StringIterator
import java.io.File

/**
 * Журнал ядра sing-box для диагностики прямо на устройстве.
 *
 * Ядро пишет сообщения через CommandServer (unix-сокет filesDir/libbox/command.sock).
 * Мы подключаемся к нему CommandClient'ом с подпиской на логи и складываем строки в файл
 * filesDir/teiker.log — его хвост показывается на главной карточкой «Журнал ядра».
 * Если VPN снова не заработает, в журнале будет видно, на каком шаге всё ломается.
 */
object EngineLog {

    private const val TAG = "EngineLog"
    private const val FILE_NAME = "teiker.log"
    private const val MAX_BYTES = 128 * 1024L
    private const val KEEP_CHARS = 64 * 1024

    @Volatile
    private var client: CommandClient? = null

    @Volatile
    private var generation = 0

    fun file(context: Context): File = File(context.applicationContext.filesDir, FILE_NAME)

    /** Последние [maxChars] символов журнала. */
    fun read(context: Context, maxChars: Int = 6000): String {
        val f = file(context)
        if (!f.exists()) return ""
        return runCatching {
            val text = f.readText()
            if (text.length > maxChars) text.takeLast(maxChars) else text
        }.getOrDefault("")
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

    fun start(context: Context) {
        stop()
        val app = context.applicationContext
        val gen = ++generation
        Thread({
            var created: CommandClient? = null
            try {
                val options = CommandClientOptions()
                options.addCommand(Libbox.CommandLog)
                val c = Libbox.newCommandClient(Handler(app), options)
                created = c
                if (gen != generation) return@Thread
                client = c
                c.connect()
                Log.d(TAG, "log client connected")
            } catch (t: Throwable) {
                Log.w(TAG, "log client failed", t)
                runCatching { created?.disconnect() }
                if (client === created) client = null
            }
        }, "teiker-log").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        generation++
        val c = client
        client = null
        if (c != null) {
            runCatching { c.disconnect() }
        }
    }

    private class Handler(private val context: Context) : CommandClientHandler {
        override fun clearLogs() = Unit

        override fun connected() = Unit

        override fun disconnected(message: String?) {
            if (!message.isNullOrBlank()) append(context, "клиент журнала отключён: $message")
        }

        override fun initializeClashMode(modeList: StringIterator?, currentMode: String?) = Unit

        override fun setDefaultLogLevel(level: Int) = Unit

        override fun updateClashMode(newMode: String?) = Unit

        override fun writeConnectionEvents(events: ConnectionEvents?) = Unit

        override fun writeGroups(message: OutboundGroupIterator?) = Unit

        override fun writeOutbounds(message: OutboundGroupItemIterator?) = Unit

        override fun writeStatus(message: StatusMessage?) = Unit

        override fun writeLogs(messageList: LogIterator?) {
            val list = messageList ?: return
            val lines = ArrayList<String>()
            while (list.hasNext()) {
                val entry: LogEntry? = list.next()
                if (entry != null) lines.add(entry.message ?: "")
            }
            if (lines.isNotEmpty()) append(context, lines.joinToString("\n"))
        }
    }
}
