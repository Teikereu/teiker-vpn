package com.teiker.vpn

import android.app.Application
import com.teiker.vpn.data.ProfileStore
import java.io.File

class TeikerApp : Application() {

    override fun onCreate() {
        super.onCreate()
        ProfileStore.init(this)
        installCrashLogger()
    }

    /**
     * Сохраняет стек последнего необработанного исключения в files/last_crash.txt.
     * Главный экран показывает этот текст карточкой «Прошлый запуск завершился ошибкой»,
     * чтобы причину вылета можно было увидеть и передать разработчику.
     */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val text = buildString {
                    append(throwable.javaClass.name).append(": ").append(throwable.message).append('\n')
                    append(throwable.stackTraceToString().take(6000))
                }
                File(filesDir, CRASH_FILE).writeText(text)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        const val CRASH_FILE = "last_crash.txt"
    }
}
