package com.eta.preciseclock.ui


// 版式参考 1812z/HyperIsland 的「关于」页（android/.../compose/page/AboutPage.kt）：
// 顶部是一个随滚动渐隐的 Hero（应用图标 + 名称 + 版本胶囊 + 一句定位），
// 下面才是常规的 Miuix 分组卡片。Hero 随列表一起滚走，不做吸附。

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.BuildConfig
import com.eta.preciseclock.R
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.Community
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Notes
import top.yukonga.miuix.kmp.icon.extended.Report
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

// 版本号只有一个来源：app/build.gradle.kts（经 BuildConfig 编译进来），不再在代码里另写一份。
private val HeroHeight = 300.dp

@Composable
fun AboutPage(
    onOpenCredits: () -> Unit,
    onOpenChangelog: () -> Unit,
    onOpenPrivacy: () -> Unit,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles
    val listState = rememberLazyListState()


    // Hero 不再随滚动做任何动画。
    // 试过「渐隐 + 高度一起收」：高度在滚动过程中变化，会让 Hero 后面的内容整体上下位移，
    // 手感就是「一滑就被往下推」的抽搐，同时 LazyColumn 每帧重新测量也带来掉帧。
    // 现在 Hero 就是普通列表项，跟着列表自然滚出去，不做缩放、不做淡出、不改高度。

    PageList(
        contentPadding = contentPadding,
        scrollBehavior = scrollBehavior,
        listState = listState
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HeroHeight),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    HeroIcon()
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = "精准时间",
                        style = styles.title1,
                        color = scheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "毫秒级对时 · 悬浮时钟",
                        style = styles.footnote1,
                        color = scheme.onSurfaceVariantSummary
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .background(scheme.surfaceContainer, RoundedCornerShape(50))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "版本 ${BuildConfig.VERSION_NAME} · build ${BuildConfig.VERSION_CODE}",
                            style = styles.footnote2,
                            color = scheme.onSurfaceVariantSummary
                        )
                    }
                }
            }
        }

        // 顺序对齐 HyperIsland 的关于页：作者在最上面，其次才是项目。
        groupTitle("开发者")
        groupCard {
            BasicComponent(
                title = "Yuan",
                summary = "@Killstar1124",
                startAction = {
                    Image(
                        painter = painterResource(R.drawable.developer_yuan),
                        contentDescription = "Yuan 的 GitHub 头像",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                    )
                },
                endActions = {
                    Icon(
                        imageVector = AppIcons.chevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(width = 10.dp, height = 16.dp),
                        tint = scheme.onSurfaceVariantSummary
                    )
                },
                onClick = {
                    runCatching {
                        ctx.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/Killstar1124")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            )
        }

        groupTitle("项目")
        groupCard {
            CheckUpdateRow()
            // 外链单独一行，右侧是链接图标而不是箭头。
            BasicComponent(
                title = "GitHub",
                summary = "Killstar1124/PreciseClock",
                startAction = { LeadingIcon(AppIcons.github) },
                endActions = {
                    Icon(
                        imageVector = AppIcons.link,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = scheme.onSurfaceVariantSummary
                    )
                },
                onClick = {
                    runCatching {
                        ctx.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/Killstar1124")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            )
            ArrowPreference(
                title = "更新日志",
                summary = "每个版本的变化",
                startAction = { LeadingIcon(AppIcons.history) },
                onClick = onOpenChangelog
            )
            ArrowPreference(
                title = "引用项目",
                summary = "本应用用到的开源库",
                startAction = { LeadingIcon(AppIcons.library) },
                onClick = onOpenCredits
            )
            ArrowPreference(
                title = "隐私协议",
                summary = "本应用如何处理数据",
                startAction = { LeadingIcon(AppIcons.shieldCheck) },
                onClick = onOpenPrivacy
            )
            BasicComponent(
                title = "问题反馈",
                summary = "反馈机型、系统版本与复现步骤",
                startAction = { LeadingIcon(AppIcons.message) },
                endActions = {
                    Icon(
                        imageVector = AppIcons.link,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = scheme.onSurfaceVariantSummary
                    )
                },
                onClick = {
                    runCatching {
                        ctx.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/Killstar1124")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            )
        }

        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) {
                Text(
                    text = "时间来源为各平台公开接口，仅用于校准本机时钟。",
                    style = styles.footnote2,
                    color = scheme.onSurfaceVariantSummary
                )
            }
        }
    }

}

/**
 * 检查更新：本应用是版本信息的家，这一行放在这里比塞进设置的「数据」组更像话。
 * 逻辑与之前一致：查 GitHub Releases 最新一条，比当前 versionName 新就提示。
 */
@Composable
private fun CheckUpdateRow() {
    val ctx = LocalContext.current
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    ArrowPreference(
        title = "检查更新",
        summary = if (checking) "正在向 GitHub 查询…" else "当前版本 ${BuildConfig.VERSION_NAME}",
        startAction = { LeadingIcon(AppIcons.refresh) },
        onClick = {
            if (checking) return@ArrowPreference
            checking = true
            scope.launch {
                val res = com.eta.preciseclock.data.Updater.latest()
                checking = false
                val rel = res.getOrNull()
                if (rel == null) {
                    AppSnackbar.show("检查更新失败：${res.exceptionOrNull()?.message ?: "网络异常"}")
                } else if (com.eta.preciseclock.data.Updater.isNewer(rel.tag, BuildConfig.VERSION_NAME)) {
                    AppSnackbar.show(
                        "发现新版本 ${rel.tag}",
                        actionLabel = "查看",
                        onAction = {
                            runCatching {
                                ctx.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse(rel.pageUrl)
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    )
                } else {
                    AppSnackbar.show("已是最新版本（${rel.tag}）")
                }
            }
        }
    )
}

/** Hero 图标：外圈主色辉光 + 一枚内嵌圆角底板，避免图标直接压在页面上显得过大。 */
@Composable
private fun HeroIcon() {
    val scheme = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier = Modifier
            .size(116.dp)
            .drawBehind {
                val r = size.minDimension / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            scheme.primary.copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        radius = r
                    ),
                    radius = r
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(shape)
                .background(scheme.surfaceContainer)
                .border(1.dp, scheme.outline.copy(alpha = 0.5f), shape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.app_icon),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(66.dp)
            )
        }
    }

}
