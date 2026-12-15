package com.preciseclock.lh.data

import android.content.Context

/**
 * 隐私协议正文。
 *
 * 正文放在 assets/privacy/privacy-zh.txt / privacy-en.txt，按当前语言读取：
 * 之前整段中文写死在 MainActivity 里，英文界面下点开还是中文，改一个标点都要重新编译。
 * 文件按「一行一段」组织，空行保留为段落间距，交给 TextInfoPage 直接渲染。
 */
object Privacy {

    private const val DIR = "privacy"

    fun paragraphs(ctx: Context): List<String> {
        // 用应用内所选语言而非系统 locale（痛点 28）：appLang 为空才跟随系统配置。
        val appLang = runCatching { Prefs.get(ctx).appLang }.getOrDefault("")
        val lang = if (appLang.isNotBlank()) appLang
                   else ctx.resources.configuration.locales[0].language
        val name = if (lang == "zh") "privacy-zh.txt" else "privacy-en.txt"
        val raw = runCatching {
            ctx.assets.open("$DIR/$name").bufferedReader().use { it.readText() }
        }.getOrNull()
        // 资源缺失时回退到中文，至少不会白屏
        val text = raw ?: runCatching {
            ctx.assets.open("$DIR/privacy-zh.txt").bufferedReader().use { it.readText() }
        }.getOrNull()
        return text?.lines()?.dropLastWhile { it.isEmpty() } ?: emptyList()
    }
}
