package com.eta.preciseclock.ui

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Prefs
import java.io.File
import java.io.InputStream
import androidx.core.net.toUri

/** 字体导入结果：ok 表示成功，message 为已本地化的提示文案。 */
data class FontResult(val ok: Boolean, val message: String)

/** Open the system document picker, then copy and validate the selected font privately. */@Composable
internal fun rememberFontPicker(prefs: Prefs, onMessage: (FontResult) -> Unit): () -> Unit {
    val context = LocalContext.current
    val res = LocalResources.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onMessage(importClockFont(context, uri, prefs))
    }
    return {
        try {
            launcher.launch(arrayOf("font/ttf", "font/*", "application/octet-stream", "application/x-font-ttf", "application/x-font-opentype"))
        } catch (_: Exception) {
            onMessage(FontResult(false, res.getString(R.string.font_msg_no_picker)))
        }
    }
}

/** Import a pasted local path or content/file URI. SAF selection is preferred on scoped-storage devices. */
internal fun importClockFontFromPath(context: Context, rawPath: String, prefs: Prefs): FontResult {
    val value = rawPath.trim()
    if (value.isBlank()) return FontResult(false, context.getString(R.string.font_msg_blank))
    return try {
        val uri = runCatching { value.toUri() }.getOrNull()
        if (uri != null && uri.scheme == "content") {
            val name = displayName(context, uri) ?: uri.lastPathSegment ?: "font.ttf"
            val stream = context.contentResolver.openInputStream(uri)
                ?: return FontResult(false, context.getString(R.string.font_msg_uri_unreadable))
            stream.use { installFont(context, name, it, prefs) }
        } else {
            val file = if (uri?.scheme == "file") File(uri.path ?: "") else File(value.removePrefix("file://"))
            if (!file.isFile || !file.canRead()) return FontResult(false, context.getString(R.string.font_msg_path_unreadable))
            file.inputStream().use { installFont(context, file.name, it, prefs) }
        }
    } catch (_: Exception) {
        FontResult(false, context.getString(R.string.font_msg_invalid))
    }
}

internal fun importClockFont(context: Context, uri: Uri, prefs: Prefs): FontResult {
    return try {
        val name = displayName(context, uri) ?: uri.lastPathSegment ?: "font.ttf"
        val stream = context.contentResolver.openInputStream(uri)
            ?: return FontResult(false, context.getString(R.string.font_msg_selected_unreadable))
        stream.use { installFont(context, name, it, prefs) }
    } catch (_: Exception) {
        FontResult(false, context.getString(R.string.font_msg_invalid))
    }
}

private fun installFont(context: Context, originalName: String, input: InputStream, prefs: Prefs): FontResult {
    val safeName = originalName.substringAfterLast('/').substringAfterLast(':')
        .replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(100).ifBlank { "font.ttf" }
    if (!safeName.endsWith(".ttf", true) && !safeName.endsWith(".otf", true)) {
        return FontResult(false, context.getString(R.string.font_msg_need_file))
    }
    val dir = File(context.filesDir, "fonts")
    if (!dir.exists() && !dir.mkdirs()) return FontResult(false, context.getString(R.string.font_msg_dir_fail))
    val temp = File(dir, "clock_import_${System.currentTimeMillis()}.tmp")
    val dest = File(dir, "clock_custom_$safeName")
    try {
        temp.outputStream().use { output -> input.copyTo(output) }
        Typeface.createFromFile(temp) // validate before replacing current selection
        if (dest.exists() && !dest.delete()) {
            temp.delete()
            return FontResult(false, context.getString(R.string.font_msg_replace_fail))
        }
        if (!temp.renameTo(dest)) {
            temp.copyTo(dest, overwrite = true)
            temp.delete()
        }
        Typeface.createFromFile(dest)
        // 只保留这一份自定义字体：换了个文件名导入后，旧字体已经没人引用，
        // 以前会一直留在 fonts/ 里，连同失败时残留的 .tmp 一起越攒越多。
        runCatching {
            dir.listFiles()?.forEach { f -> if (f.name != dest.name) f.delete() }
        }
        prefs.customFontFile = dest.name
        prefs.clockFont = "custom"
        return FontResult(true, context.getString(R.string.font_msg_success, safeName))
    } catch (_: Exception) {
        temp.delete()
        return FontResult(false, context.getString(R.string.font_msg_invalid))
    }
}

private fun displayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}.getOrNull()
