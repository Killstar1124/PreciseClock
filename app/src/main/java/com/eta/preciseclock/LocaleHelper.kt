package com.eta.preciseclock

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

/**
 * 应用内语言包裹：在 Activity 的 attachBaseContext 里按所选语言套一层配置。
 * lang 为 "" 时跟随系统，原样返回；"zh" 对应默认中文资源，"en" 对应 values-en。
 */
object LocaleHelper {

    fun wrap(ctx: Context, lang: String): Context {
        val locale = when (lang) {
            "zh" -> Locale("zh", "CN")
            "en" -> Locale("en")
            else -> return ctx
        }
        Locale.setDefault(locale)
        val config = Configuration(ctx.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        return ctx.createConfigurationContext(config)
    }
}
