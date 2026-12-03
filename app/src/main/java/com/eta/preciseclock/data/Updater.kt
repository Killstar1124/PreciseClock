package com.eta.preciseclock.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Arrays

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
        val apkUrl: String? = null
    )

    suspend fun latest(): Result<Release> = withContext(Dispatchers.IO) {
        val api = runCatching { apiLatest() }
        api.getOrNull()?.let { return@withContext it }

        // API 不可用（限流 / 网络异常等）时走网页重定向兜底
        val web = runCatching { webLatest() }
        web.getOrNull()?.let { return@withContext it }

        // GitHub 整条链路都到不了时，最后走 jsDelivr 镜像读 version.json
        runCatching { mirrorLatest() }.getOrElse { e ->
            Log.w("PreciseClock", "update check fail: ${e.message}")
            Result.failure(e)
        }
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
        val notes = json.optString("body").take(600)
        val apkUrl = json.optJSONArray("assets")?.let { assets ->
            (0 until assets.length()).mapNotNull { i ->
                assets.optJSONObject(i)?.let { a ->
                    val fileName = a.optString("name")
                    if (fileName.endsWith(".apk", ignoreCase = true)) a.optString("browser_download_url")
                    else null
                }
            }.firstOrNull()
        }
        return Result.success(Release(tag, name, pageUrl, notes, apkUrl))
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

    /** a 比 b 新则返回 true */
    fun isNewer(a: String, b: String): Boolean {
        val pa = numeric(a).split('.', '-').mapNotNull { it.toIntOrNull() }
        val pb = numeric(b).split('.', '-').mapNotNull { it.toIntOrNull() }
        if (pa.isEmpty() || pb.isEmpty()) return false
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /**
     * 下载 APK 到私有目录 filesDir/update。每次先清掉旧包；
     * [onProgress] 回传 0..100，拿不到总大小时回传 -1（仅 indeterminate）。
     */
    suspend fun downloadApk(
        ctx: Context,
        url: String,
        onProgress: (Int) -> Unit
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
        conn.connect()
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            throw IllegalStateException("HTTP ${conn.responseCode}")
        }
        val total = conn.contentLengthLong.coerceAtLeast(0)
        try {
            conn.inputStream.use { input ->
                FileOutputStream(target).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        // 取消下载：协程被中断时立刻停手，半成品由调用方清理。
                        if (!isActive) throw kotlinx.coroutines.CancellationException("Cancelled")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        read += n
                        onProgress(if (total > 0) (read * 100 / total).toInt().coerceIn(0, 100) else -1)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (!target.exists() || target.length() == 0L) {
            target.delete()
            throw IllegalStateException("Empty APK")
        }
        target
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
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
        }
        ctx.startActivity(intent)
        return true
    }
}
