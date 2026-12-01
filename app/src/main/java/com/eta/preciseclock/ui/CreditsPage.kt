package com.eta.preciseclock.ui

// 引用项目整页：版式照 HyperIsland 的「引用」页——
// 顶部一张感谢卡，下面「引用项目」分组，每行 = 项目名 + 主页地址 + 右侧链接图标。
// 内容由 AboutLibraries 插件在编译期扫描依赖生成（R.raw.aboutlibraries），不再手写。

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 按组织合并后的一条：org 名称 + 模块数 + 主页 */
private data class OrgItem(val org: String, val count: Int, val url: String)

/** 参考项目：这几项是真在实现上参考过的，单独列出，不按依赖表平铺 */
private val REFERENCED = listOf(
    Triple("Miuix", "https://github.com/compose-miuix-ui/miuix", "界面框架与组件、图标库"),
    Triple("AndroidLiquidGlass", "https://github.com/Kyant0/AndroidLiquidGlass", "液态玻璃底栏的原始实现"),
    Triple("KernelSU", "https://github.com/tiann/KernelSU", "底栏观感对照与参数标定"),
    Triple("HyperIsland ToolKit", "https://github.com/D4vidDf/HyperIsland-ToolKit", "超级岛 focus 参数构建"),
    Triple("AboutLibraries", "https://github.com/mikepenz/AboutLibraries", "本页的依赖清单生成"),
)

private data class LibItem(
    val name: String,
    val version: String,
    val license: String,
    val url: String,
    val group: String
)

@Composable
fun CreditsPage(
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles
    val libraries = remember { readLibraries(ctx) }

    val orgs = remember { groupByOrg(libraries) }

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupCard {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 18.dp)) {
                Text(
                    text = "PreciseClock 开发过程中参考或引用了以下项目的部分或全部内容，" +
                        "感谢这些项目提供的支持。",
                    style = styles.body2,
                    color = scheme.onSurfaceVariantSummary
                )
            }
        }

        groupTitle("参考项目")
        groupCard {
            REFERENCED.forEach { (name, url, _note) ->
                BasicComponent(
                    title = name,
                    summary = url,
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(18.dp, 12.dp),
                    onClick = { openUrl(ctx, url) },
                    endActions = { Icon(imageVector = AppIcons.link, contentDescription = null) }
                )
            }
        }

        // 依赖清单按组织合并：androidx.* 几十个模块合成一行，不再一个模块占一行刷屏。
        groupTitle("依赖 · 按组织合并（${
            libraries.size
        } 个模块）")
        groupCard {
            orgs.forEach { org ->
                BasicComponent(
                    title = org.org,
                    summary = "${org.count} 个模块",
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(18.dp, 12.dp),
                    onClick = if (org.url.isBlank()) null else { { openUrl(ctx, org.url) } },
                    endActions = {
                        if (org.url.isNotBlank()) {
                            Icon(imageVector = AppIcons.link, contentDescription = null)
                        }
                    }
                )
            }
        }

        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) {
                Text(
                    text = "清单由 AboutLibraries 在构建期扫描依赖生成；许可信息里多数为 Apache-2.0 / MIT，允许闭源分发。",
                    style = styles.footnote2,
                    color = scheme.onSurfaceVariantSummary
                )
            }
        }
    }
}

private fun openUrl(ctx: Context, url: String) {
    runCatching {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/** 把 uniqueId 的组织前缀聚合起来，例如 androidx.core、androidx.activity 都归到 androidx。 */
private fun groupByOrg(list: List<LibItem>): List<OrgItem> {
    val byOrg = LinkedHashMap<String, MutableList<LibItem>>()
    list.forEach { lib ->
        val raw = lib.group.ifBlank { lib.url }.ifBlank { lib.name }
        val org = raw.substringBefore(':')
            .split('.').take(2).joinToString(".")
            .ifBlank { raw.substringBefore(':') }
        byOrg.getOrPut(org) { mutableListOf() }.add(lib)
    }
    return byOrg.entries.sortedBy { it.key.lowercase() }.map { (org, libs) ->
        OrgItem(org = org, count = libs.size, url = libs.firstNotNullOfOrNull { it.url.takeIf(String::isNotBlank) } ?: "")
    }
}

/** 解析 AboutLibraries 生成的 JSON（字段：name / artifactVersion / licenses / website） */
private fun readLibraries(ctx: Context): List<LibItem> = runCatching {
    val json = ctx.resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() }
    val root = JSONObject(json)
    val arr = root.optJSONArray("libraries") ?: return emptyList()
    val list = ArrayList<LibItem>(arr.length())
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val name = o.optString("name").ifBlank { o.optString("uniqueId") }
        if (name.isBlank()) continue
        val licenses = o.optJSONArray("licenses")
        val license = if (licenses == null) "" else buildList {
            for (j in 0 until licenses.length()) add(licenses.optString(j))
        }.joinToString(", ")
        val website = o.optString("website").ifBlank {
            // 没有官网时退化为 Maven 坐标链接，至少点得动
            val uid = o.optString("uniqueId")
            if (uid.isBlank()) "" else "https://mvnrepository.com/artifact/$uid"
        }
        list.add(
            LibItem(
                name = name,
                version = o.optString("artifactVersion"),
                license = license,
                url = website,
                group = o.optString("group")
            )
        )
    }
    list.sortedBy { it.name.lowercase() }
}.getOrDefault(emptyList())
