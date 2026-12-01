package com.eta.preciseclock.ui

import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/** Shared, bounded font choices; unknown imported values safely fall back to system/normal. */
internal val CLOCK_FONT_IDS = listOf("system", "sans", "serif", "mono", "custom")
internal val CLOCK_WEIGHT_IDS = listOf("normal", "medium", "bold")

internal fun clockComposeFamily(id: String, prefs: com.eta.preciseclock.data.Prefs? = null, context: android.content.Context? = null): FontFamily {
    if (id == "custom" && prefs != null && context != null) {
        val file = java.io.File(java.io.File(context.filesDir, "fonts"), prefs.customFontFile)
        if (file.isFile) return try { FontFamily(androidx.compose.ui.text.font.Font(file, weight = FontWeight.Normal)) } catch (_: Exception) { FontFamily.Default }
    }
    return when (id) {
    "sans" -> FontFamily.SansSerif
    "serif" -> FontFamily.Serif
    "mono" -> FontFamily.Monospace
    else -> FontFamily.Default
    }
}

internal fun clockComposeWeight(id: String): FontWeight = when (id) {
    // Android TextView exposes only normal/bold style selection here; map medium consistently.
    "medium" -> FontWeight.Bold
    "bold" -> FontWeight.Bold
    else -> FontWeight.Normal
}

internal fun clockAndroidTypeface(id: String, weight: String, prefs: com.eta.preciseclock.data.Prefs? = null, context: android.content.Context? = null): Typeface {
    val style = when (weight) {
        "medium" -> Typeface.BOLD
        "bold" -> Typeface.BOLD
        else -> Typeface.NORMAL
    }
    if (id == "custom" && prefs != null && context != null) {
        val file = java.io.File(java.io.File(context.filesDir, "fonts"), prefs.customFontFile)
        if (file.isFile) return try { Typeface.create(Typeface.createFromFile(file), style) } catch (_: Exception) { Typeface.DEFAULT }
    }
    val family = when (id) {
        "sans" -> Typeface.SANS_SERIF
        "serif" -> Typeface.SERIF
        "mono" -> Typeface.MONOSPACE
        else -> Typeface.DEFAULT
    }
    return Typeface.create(family, style)
}
