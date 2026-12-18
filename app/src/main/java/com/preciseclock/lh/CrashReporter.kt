package com.preciseclock.lh

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 崩溃记录。
 *
 * 最糟的情况是「一打开就崩」：这条路上崩溃对话框永远等不到下一次成功启动，
 * 所以日志要同时落到两个地方——
 * - 私有目录 `filesDir/crash.txt`：下次成功启动时弹窗直接展示，可复制 / 分享；
 * - 外部目录 `Android/data/<包名>/files/crash.txt`：应用起不来时，用文件管理器也能翻到；
 * - 另有 `crash-history.txt` 追加最近若干条，避免只剩最后一条看不出规律。
 */
object CrashReporter {

    private const val FILE = "crash.txt"
    private const val HISTORY = "crash-history.txt"

    /** 历史文件最多留几条，防止反复崩溃把它撑成几十 MB（当前只保留最近一条） */
    private const val HISTORY_MAX = 1

    /** 单份日志文件的硬上限（256 KB）：超长栈只保留开头一段，避免磁盘被一条栈写满 */
    private const val MAX_BYTES = 256 * 1024

    internal fun capSize(text: String): String {
        if (text.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) return text
        // 按字符累加字节数，停在不超过上限的完整码点处：
        // 直接 copyOfRange(0, MAX_BYTES) 会把中文等多字节字符切断，重建出 U+FFFD 乱码。
        val out = StringBuilder(text.length.coerceAtMost(MAX_BYTES))
        var used = 0
        for (ch in text) {
            val n = ch.toString().toByteArray(Charsets.UTF_8).size
            if (used + n > MAX_BYTES) break
            out.append(ch)
            used += n
        }
        return out.toString() + "\n[日志过长，已截断]"
    }

    fun install(ctx: Context) {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            bumpCrashCount(ctx)
            record(ctx, "未捕获异常", thread.name, throwable.stackTraceToString())
            prev?.uncaughtException(thread, throwable)
        }
    }

    // ---------- 连崩计数：给「安全模式」用 ----------

    private const val COUNT = "crash-count.txt"

    fun bumpCrashCount(ctx: Context) {
        runCatching { File(ctx.filesDir, COUNT).writeText((crashCount(ctx) + 1).toString()) }
    }

    fun crashCount(ctx: Context): Int =
        runCatching { File(ctx.filesDir, COUNT).readText().trim().toInt() }.getOrDefault(0)

    /**
     * 启动并跑过几秒没崩就清零。
     * 崩在开屏（组合期抛异常）时这段代码根本轮不到执行，计数会留着，下次进来就能进安全模式。
     */
    fun markHealthy(ctx: Context) {
        runCatching { File(ctx.filesDir, COUNT).delete() }
    }

    /**
     * 记录「被兜住、没崩但出错了」的异常：崩溃对话框只看得见未捕获异常，
     * 前台服务 / 开屏初始化里这类问题会被 runCatching 吞掉，
     * 不落盘就永远不知道现场发生了什么。写入格式与致命栈一致。
     */
    fun note(ctx: Context, tag: String, t: Throwable) {
        record(ctx, tag, Thread.currentThread().name, t.stackTraceToString())
    }

    fun record(ctx: Context, tag: String, thread: String, stack: String) {
        runCatching {
            val text = buildString {
                appendLine("[$tag]")
                appendLine(
                    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                )
                appendLine("thread=$thread")
                appendLine("sdk=${android.os.Build.VERSION.SDK_INT} device=${android.os.Build.MODEL}")
                appendLine(stack)
            }
            writeBoth(ctx, FILE, text)
            appendHistory(ctx, text)
        }
    }

    private fun appendHistory(ctx: Context, text: String) {
        runCatching {
            val f = File(ctx.filesDir, HISTORY)
            val old = if (f.isFile) f.readText() else ""
            val merged = capSize(
                (text + "\n---\n" + old)
                    .split("\n---\n")
                    .take(HISTORY_MAX)
                    .joinToString("\n---\n")
            )
            f.writeText(merged)
            ctx.getExternalFilesDir(null)?.let { File(it, HISTORY).writeText(merged) }
        }
    }

    private fun writeBoth(ctx: Context, name: String, text: String) {
        val capped = capSize(text)
        runCatching { File(ctx.filesDir, name).writeText(capped) }
        runCatching { ctx.getExternalFilesDir(null)?.let { File(it, name).writeText(capped) } }
    }

    fun read(ctx: Context): String? =
        File(ctx.filesDir, FILE).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }

    /** 私有 / 外部 / 历史 三份拼起来给「崩溃日志」页展示；外部那份往往是最新的。 */
    fun readAll(ctx: Context): String {
        val parts = buildList {
            ctx.getExternalFilesDir(null)?.let { File(it, FILE) }
                ?.takeIf { it.isFile }?.let { add(it.readText()) }
            File(ctx.filesDir, FILE).takeIf { it.isFile }?.let { add(it.readText()) }
            // 历史即便在旧版本里攒下了超过上限的条数，读的时候也只取最近的 HISTORY_MAX 条。
            File(ctx.filesDir, HISTORY).takeIf { it.isFile }?.readText()
                ?.takeIf { it.isNotBlank() }
                ?.let { hist -> add(hist.split("\n---\n").take(HISTORY_MAX).joinToString("\n---\n")) }
        }
        return parts.filter { it.isNotBlank() }.distinct().joinToString("\n\n========\n\n")
    }

    /** 清掉「待展示的最新一条」，历史批次保留（启动弹窗读完最新栈后调用）。 */
    fun clear(ctx: Context) {
        runCatching { File(ctx.filesDir, FILE).delete() }
        runCatching { ctx.getExternalFilesDir(null)?.let { File(it, FILE).delete() } }
    }

    /** 彻底清空：私有 / 外部 / 历史四份都删（恢复默认设置时调用）。 */
    fun clearAll(ctx: Context) {
        clear(ctx)
        runCatching { File(ctx.filesDir, HISTORY).delete() }
        runCatching { ctx.getExternalFilesDir(null)?.let { File(it, HISTORY).delete() } }
    }

    /** 外部目录那份的绝对路径，显示给用户方便用文件管理器按图去翻。 */
    fun externalPath(ctx: Context): String? =
        ctx.getExternalFilesDir(null)?.let { File(it, FILE).absolutePath }
}
