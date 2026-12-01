package com.eta.preciseclock

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 把最后一次未捕获异常落到私有目录，下次启动时弹出来给用户看。
 *
 * 本机没有模拟器、也连不上 adb，崩溃栈拿不到；先落盘，下次打开应用直接显示，
 * 用户把那段文字发回来就能定位是哪一行抛的。
 */
object CrashReporter {

    private const val FILE = "crash.txt"

    fun install(ctx: Context) {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                File(ctx.filesDir, FILE).writeText(
                    buildString {
                        appendLine(
                            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                                .format(Date())
                        )
                        appendLine("thread=${thread.name}")
                        appendLine(throwable.stackTraceToString())
                    }
                )
            }
            prev?.uncaughtException(thread, throwable)
        }
    }

    fun read(ctx: Context): String? =
        File(ctx.filesDir, FILE).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }

    fun clear(ctx: Context) {
        runCatching { File(ctx.filesDir, FILE).delete() }
    }
}
