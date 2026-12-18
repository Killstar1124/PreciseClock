package com.preciseclock.lh

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * 应用内语言包裹：在 Activity 的 attachBaseContext 里按所选语言套一层配置。
 * lang 为 "" 时跟随系统，原样返回；"zh" 对应默认中文资源，"en" 对应 values-en。
 *
 * Android 13 起系统也有「应用 → 语言」入口（靠 Manifest 的 android:localeConfig 声明）。
 * 两处入口必须对得上，否则会出现「站内显示英文、系统里写着跟随系统」这类矛盾：
 * - 用户在系统里改 → [systemLang] 读回来并覆盖站内设置（系统优先）；
 * - 用户在站内改 → [pushToSystem] 同步写回系统，系统设置页里的选项跟着变。
 */
object LocaleHelper {

    /** 站内可选语言，与资源目录一致 */
    val SUPPORTED = listOf("", "zh", "en")

    /**
     * 应用内显式选择的语言对应的 Locale；跟随系统时为 null。
     * 不写进 [Locale.setDefault]（那是进程级全局，会影响没走包裹 Context 的格式化代码），
     * 只在本 object 内持有，供需要 locale 的格式化器（如 TimeFmt）读取。
     */
    @Volatile
    var appLocale: Locale? = null

    /**
     * 仅设置 [appLocale]，不创建 Configuration Context。
     * 供 Application / Receiver / Service 等无 Activity.attachBaseContext 的入口调用：
     * 进程被这些组件冷启动时，TimeFmt/倒计时等格式化器也要用应用语言而非系统语言。
     */
    fun initAppLocale(lang: String) {
        appLocale = when (lang) {
            "zh" -> Locale.forLanguageTag("zh-CN")
            "en" -> Locale.forLanguageTag("en")
            else -> null
        }
    }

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

    /**
     * 把系统「应用语言」里的选择归一成站内的 zh / en。
     *
     * 返回 "" 表示系统里没做过选择（跟随系统）：不能把它当成「中文」，
     * 否则系统语言是英文的用户会被钉在中文界面上。
     */
    fun systemLang(ctx: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return ""
        return runCatching {
            val lm = ctx.getSystemService(LocaleManager::class.java) ?: return ""
            val list = lm.applicationLocales
            if (list.isEmpty) return ""
            when (list.get(0).language.lowercase(Locale.ROOT)) {
                "zh" -> "zh"
                "en" -> "en"
                // 系统里选了本应用不支持的语言：站内不认，交回「跟随系统」
                else -> ""
            }
        }.getOrDefault("")
    }

    /**
     * 把站内选择写回系统，让设置里的「应用 → 语言」与站内一致。
     * 传 "" 表示清空应用级覆盖，退回跟随系统。
     */
    fun pushToSystem(ctx: Context, lang: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        runCatching {
            val lm = ctx.getSystemService(LocaleManager::class.java) ?: return
            lm.applicationLocales = when (lang) {
                "zh" -> LocaleList.forLanguageTags("zh-CN")
                "en" -> LocaleList.forLanguageTags("en")
                // 空 LocaleList 才是「跟随系统」；塞 Locale.getDefault() 会把系统语言固化下来
                else -> LocaleList.getEmptyLocaleList()
            }
        }
    }
}
