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

    /**
     * 应用内显式选择的语言对应的 Locale；跟随系统时为 null。
     * 不写进 [Locale.setDefault]（那是进程级全局，会影响没走包裹 Context 的格式化代码），
     * 只在本 object 内持有，供需要 locale 的格式化器（如 TimeFmt）读取。
     */
    @Volatile
    var appLocale: Locale? = null

    fun wrap(ctx: Context, lang: String): Context {
        val locale = when (lang) {
            // 用语言标签构造：Locale(String, String) 在 Java 19 起已弃用
            "zh" -> Locale.forLanguageTag("zh-CN")
            "en" -> Locale.forLanguageTag("en")
            else -> {
                appLocale = null
                return ctx
            }
        }
        appLocale = locale
        val config = Configuration(ctx.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        return ctx.createConfigurationContext(config)
    }
}
