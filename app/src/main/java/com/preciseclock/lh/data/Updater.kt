package com.preciseclock.lh.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Arrays
import java.util.Locale

/**
 * 检查更新：读最新 Release 版本号；API 链路同时取附件 APK 直链，支持应用内下载与安装，
 * 网页 / 镜像兜底拿不到直链时退回跳发布页由用户手动装。
 *
 * 链路：REST API（拿发布说明 + APK 附件）→ GitHub 网页重定向兜底 → jsDelivr 镜像读 version.json。
 * 匿名 API 有每小时 60 次限额，运营商 NAT 出口常被打满；国内网络连不上 GitHub 时，
 * 最后由镜像提供版本号，镜像可达性为尽力而为。
 */
object Updater {

    private const val OWNER = "Killstar1124"
    private const val REPO = "PreciseClock"
    private const val UA = "PreciseClock-Updater"
    /** 更新包绝对大小上限（50MB）：本应用体积远小于此，超出即为异常响应。 */
    private const val MAX_APK_BYTES = 50L * 1024 * 1024

    // 国内网络常连不上 GitHub：API 与网页兜底都失败后，改从 jsDelivr 镜像读仓库根目录的
    // version.json（静态文件，随 main 分支提交更新）。多个子域依次尝试，可达性尽力而为。
    private val MIRROR_URLS = listOf(
        "https://gcore.jsdelivr.net/gh/$OWNER/$REPO@main/version.json",
        "https://cdn.jsdelivr.net/gh/$OWNER/$REPO@main/version.json",
        "https://fastly.jsdelivr.net/gh/$OWNER/$REPO@main/version.json"
    )

    data class Release(
        val tag: String,
        val name: String,
        val pageUrl: String,
        val notes: String,
        /** Release 附件里的 APK 直链；网页/镜像兜底拿不到时为 null，只能跳发布页。 */
        val apkUrl: String? = null,
        /** GitHub asset 的 digest（形如 sha256:xxx）；有则在下载后校验完整性，没有则跳过。 */
        val apkSha256: String? = null
    )

    /**
     * 三路并行竞速：API（信息最全，带 APK 直链/哈希）、网页重定向、jsDelivr 镜像同时发。
     * 等待时间从串行的 ~18s 降到最慢一路 ~6s；结果按质量优先挑选，而不是谁快用谁：
     * API 成功用 API，否则网页，否则镜像。任一路成功就不算失败。
     */
    suspend fun latest(): Result<Release> = withContext(Dispatchers.IO) {
        // runCatching 会把取消异常吞成普通失败，导致取消后网络还在跑；显式重抛 CancellationException。
        fun <T> guard(block: () -> T): Result<T> = runCatching {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            }
        }
        val results = coroutineScope {
            awaitAll(
                async { guard { apiLatest() } },
                async { guard { webLatest() } },
                async { guard { mirrorLatest() } },
            )
        }
        val api = results[0].getOrNull()
        if (api != null) return@withContext api
        val web = results[1].getOrNull()
        if (web != null) return@withContext web
        val mirror = results[2].getOrNull()
        if (mirror != null) return@withContext mirror

        // apiLatest() 等内部用 Result.failure(...) 表达失败（不是抛异常），
        // 所以异常既可能在 runCatching 的外层，也可能在内层 Result 里，两处都要找。
        val err = listOf(results[0], results[1], results[2]).firstNotNullOfOrNull { outer ->
            outer.getOrNull()?.exceptionOrNull() ?: outer.exceptionOrNull()
        } ?: IllegalStateException("All update sources failed")
        Log.w("PreciseClock", "update check fail: ${err.message}")
        Result.failure(err)
    }

    private fun apiLatest(): Result<Release> {
        val url = URL("https://api.github.com/repos/$OWNER/$REPO/releases/latest")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", UA)
        }
        val code = conn.responseCode
        if (code == 404) {
            conn.disconnect()
            return Result.failure(IllegalStateException("No release published"))
        }
        if (code == 403 || code == 429) {
            conn.disconnect()
            // 限流：交给网页兜底，不当成最终失败
            throw IllegalStateException("API rate limited ($code)")
        }
        if (code !in 200..299) {
            conn.disconnect()
            return Result.failure(IllegalStateException("HTTP $code"))
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val json = JSONObject(body)
        val tag = json.optString("tag_name").ifBlank { "latest" }
        val name = json.optString("name").ifBlank { tag }
        val pageUrl = json.optString("html_url").ifBlank {
            "https://github.com/$OWNER/$REPO/releases/latest"
        }
        val notes = truncateJsonText(json.optString("body"), 600)
        var apkUrl: String? = null
        var apkSha256: String? = null
        json.optJSONArray("assets")?.let { assets ->
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val fileName = a.optString("name")
                if (!fileName.endsWith(".apk", ignoreCase = true)) continue
                apkUrl = a.optString("browser_download_url")
                // GitHub 从 2024 起在 asset 上带 digest（sha256:hex）。取出来供下载后核对，
                // 老 Release 没有该字段时为空，校验自然跳过，不影响兼容。
                val digest = a.optString("digest").ifBlank { a.optString("sha256") }
                apkSha256 = digest.removePrefix("sha256:").takeIf { it.length == 64 }
                break
            }
        }
        return Result.success(Release(tag, name, pageUrl, notes, apkUrl, apkSha256))
    }

    private fun webLatest(): Result<Release> {
        val conn = (URL("https://github.com/$OWNER/$REPO/releases/latest").openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("User-Agent", UA)
        }
        val code = conn.responseCode
        val loc = conn.getHeaderField("Location")
        conn.disconnect()

        if (code == 404) {
            return Result.failure(IllegalStateException("No release published"))
        }
        if (loc.isNullOrBlank()) {
            return Result.failure(IllegalStateException("HTTP $code"))
        }
        // Location 形如 https://github.com/.../releases/tag/v1.25
        val tag = loc.substringAfterLast("/tag/").ifBlank { "latest" }
        return Result.success(
            Release(
                tag = tag,
                name = tag,
                pageUrl = loc,
                notes = "",
                apkUrl = null
            )
        )
    }

    /** jsDelivr 镜像兜底：多个子域依次读仓库根目录 version.json，取最新版本号与发布页。 */
    private fun mirrorLatest(): Result<Release> {
        var last: Throwable? = null
        for (url in MIRROR_URLS) {
            val res = runCatching { fetchMirror(url) }
            res.getOrNull()?.let { return Result.success(it) }
            last = res.exceptionOrNull() ?: last
        }
        return Result.failure(last ?: IllegalStateException("Mirror unreachable"))
    }

    private fun fetchMirror(url: String): Release {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("User-Agent", UA)
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            throw IllegalStateException("HTTP $code")
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val json = JSONObject(body)
        val versionName = json.optString("versionName").ifBlank {
            throw IllegalStateException("version.json missing version")
        }
        val pageUrl = json.optString("pageUrl").ifBlank {
            "https://github.com/$OWNER/$REPO/releases/latest"
        }
        return Release(
            tag = versionName,
            name = versionName,
            pageUrl = pageUrl,
            notes = "",
            apkUrl = null
        )
    }

    /** 把 "v1.10" / "1.10" 这类 tag 归一成可比较的数字串 */
    fun numeric(tag: String): String = tag.trim().removePrefix("v").removePrefix("V")

    /**
     * 按字符数截断；若切到一半的 UTF-16 高代理位（emoji 等增补平面字符），
     * 回退一位丢掉孤立代理，避免尾巴上出现半个乱码字符。
     */
    internal fun truncateJsonText(s: String, max: Int): String {
        if (s.length <= max) return s
        var end = max
        if (end > 0 && Character.isHighSurrogate(s[end - 1])) end--
        return s.substring(0, end)
    }

    /** a 比 b 新则返回 true。数字段相同再看预发布后缀：1.34-rc03 比 1.34 旧。 */
    fun isNewer(a: String, b: String): Boolean {
        val pa = parseVersion(a) ?: return false
        val pb = parseVersion(b) ?: return false
        for (i in 0 until maxOf(pa.nums.size, pb.nums.size)) {
            val x = pa.nums.getOrElse(i) { 0 }
            val y = pb.nums.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return when {
            // 同号时：正式版新于预发布版
            !pa.pre && !pb.pre -> false
            pa.pre && !pb.pre -> false
            !pa.pre && pb.pre -> true
            else -> pa.preSeq > pb.preSeq
        }
    }

    private class Ver(val nums: List<Int>, val pre: Boolean, val preSeq: Int)

    /**
     * 拆版本号：纯数字部分参与逐段比较，剩下带字母的尾巴算预发布（rc / beta / alpha）并按其中的序号排。
     * 之前按 '.' 和 '-' 一刀切再取数字，「1.34-rc03」会被当成「1.34.3」或「1.34」，和正式版比容易误判。
     */
    private fun parseVersion(tag: String): Ver? {
        val raw = numeric(tag)
        val body = raw.takeWhile { it.isDigit() || it == '.' }
        val nums = body.split('.').mapNotNull { it.toIntOrNull() }
        if (nums.isEmpty()) return null
        val suffix = raw.substring(body.length).lowercase(Locale.ROOT)
        return Ver(
            nums = nums,
            pre = suffix.any { it.isLetter() },
            preSeq = suffix.filter { it.isDigit() }.toIntOrNull() ?: 0
        )
    }

    /**
     * 下载 APK 到私有目录 filesDir/update。每次先清掉旧包；
     * [onProgress] 回传 0..100，拿不到总大小时回传 -1（仅 indeterminate）。
     */
    suspend fun downloadApk(
        ctx: Context,
        url: String,
        onProgress: (Int) -> Unit,
        expectedSha256: String? = null
    ): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.filesDir, "update").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "PreciseClock-latest.apk")

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 20000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
        }
        // connect / responseCode 也纳入 try：抛异常时同样要 disconnect 并删半成品，
        // 否则 socket 泄漏、残缺 APK 留到下次下载才被清。
        var total = 0L
        try {
            conn.connect()
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            total = conn.contentLengthLong.coerceAtLeast(0)
            conn.inputStream.use { input ->
                FileOutputStream(target).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        // 取消下载：协程被中断时立刻停手，半成品由调用方清理。
                        if (!isActive) throw kotlinx.coroutines.CancellationException("Cancelled")
                        val n = input.read(buf)
                        if (n < 0) break
                        // 绝对大小上限：即使服务端没给 Content-Length，也不让坏响应写满存储。
                        if (read + n > MAX_APK_BYTES) {
                            throw IllegalStateException("APK too large (> ${MAX_APK_BYTES / 1024 / 1024}MB)")
                        }
                        out.write(buf, 0, n)
                        read += n
                        onProgress(if (total > 0) (read * 100 / total).toInt().coerceIn(0, 100) else -1)
                    }
                }
            }
        } catch (e: Exception) {
            target.delete()
            throw e
        } finally {
            conn.disconnect()
        }
        if (!target.exists() || target.length() == 0L) {
            target.delete()
            throw IllegalStateException("Empty APK")
        }
        // 服务端给了长度就必须对齐：连接被中途掐断时流会正常结束，落盘的是半个包，
        // 这种截断包不该留到安装器那一步才报「解析失败」。
        if (total > 0 && target.length() != total) {
            val got = target.length()
            target.delete()
            throw IllegalStateException("Truncated APK: $got/$total")
        }
        // Release asset 带 digest 时做 SHA-256 完整性校验：长度对得上也可能是被篡改的内容，
        // 哈希不一致的包装不上表面签名那一关，直接在这里拦掉并删掉半成品。
        if (!expectedSha256.isNullOrBlank()) {
            val actual = runCatching { sha256(target) }.getOrNull()
            if (!actual.equals(expectedSha256, ignoreCase = true)) {
                target.delete()
                throw IllegalStateException("APK sha256 mismatch")
            }
        }
        target
    }

    /** 流式算文件 SHA-256，避免把整个 APK 读进内存。 */
    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * 安装前校验：包名必须与本机一致，且签名证书集合与已安装应用相同，
     * 防止损坏包、被替换的包或其它应用伪装成更新包装上。
     */
    fun verifyApk(ctx: Context, file: File): Boolean = runCatching {
        val pm = ctx.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        }
        val pkg = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: return@runCatching false
        if (pkg.packageName != ctx.packageName) return@runCatching false
        val installed = pm.getPackageInfo(ctx.packageName, flags)
        val apkSigs = signers(pkg)
        val instSigs = signers(installed)
        apkSigs.isNotEmpty() && instSigs.any { inst ->
            apkSigs.any { Arrays.equals(it, inst) }
        }
    }.getOrDefault(false)

    @Suppress("DEPRECATION")
    private fun signers(pkg: PackageInfo?): List<ByteArray> {
        if (pkg == null) return emptyList()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val si = pkg.signingInfo
            val arr = if (si?.hasMultipleSigners() == true) si.apkContentsSigners
            else si?.signingCertificateHistory
            arr?.map { it.toByteArray() } ?: emptyList()
        } else {
            pkg.signatures?.map { it.toByteArray() } ?: emptyList()
        }
    }

    /** 调起系统安装器；APK 经 FileProvider 授读权限。校验不通过返回 false，不拉起安装。 */
    fun installApk(ctx: Context, file: File): Boolean {
        if (!verifyApk(ctx, file)) return false
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        // Android 10 起 ACTION_INSTALL_PACKAGE 弃用：ACTION_VIEW 同样会落到系统安装器，
        // 老系统上仍用旧动作，避免个别 ROM 的安装器不认 VIEW。
        val intent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            }
        } else {
            @Suppress("DEPRECATION")
            Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            }
        }
        val started = runCatching { ctx.startActivity(intent) }.isSuccess
        return started
    }
}
