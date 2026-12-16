package com.preciseclock.lh.ui

// 版式参考 HyperNavBar/HyperNavBar 的「关于」页（ui/screen/about/AboutPage.kt）：
// Hero 挂在背景层、不随列表滚动，随 scrollProgress 分三段淡出并缩小 5%——
// 版本号 0.05→0.20、应用名 0.20→0.35、图标 0.35→0.50，scale = 1 - progress×0.05；
// 列表首项是与 Hero 同高的占位项（key = "logoSpacer"），卡片因此从 Hero 下方开始，
// 滚上去时正是盖在 Hero 身上、把它挡掉。图标 92dp、名称 31sp Bold、版本 13sp。

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.preciseclock.lh.BuildConfig
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import kotlinx.coroutines.launch
import com.preciseclock.lh.ui.MBasicComponent as BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import com.preciseclock.lh.ui.MArrowPreference as ArrowPreference
import com.preciseclock.lh.ui.MSwitchPreference as SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.core.net.toUri

// 版本号只有一个来源：app/build.gradle.kts（经 BuildConfig 编译进来），不再在代码里另写一份。
private val HeroTopAir = 16.dp      // Hero 与顶栏之间的留白
private val HeroBottomAir = 48.dp   // Hero 与第一张卡片之间的留白

/** 把线性进度映射到某一段区间内（0.20→0.35 这类），区间外各自夹到 0 / 1。 */
private fun stage(progress: Float, start: Float, end: Float): Float =
    ((progress - start) / (end - start)).coerceIn(0f, 1f)

@Composable
fun AboutPage(
    prefs: Prefs,
    onOpenCredits: () -> Unit,
    onOpenChangelog: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onNewRelease: (com.preciseclock.lh.data.Updater.Release) -> Unit,
    pendingRelease: com.preciseclock.lh.data.Updater.Release?,
    /** 自动检查开关与手动检查合并到关于页（痛点 26）：默认值在调用处给，避免破坏其它调用方。 */
    onAutoCheckChange: (Boolean) -> Unit = {},
    autoCheckUpdate: Boolean = true,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    val scheme = appColors()
    val styles = appTextStyles()
    val density = LocalDensity.current
    val listState = rememberLazyListState()

    // 顶栏高度由 Scaffold 布局测量后回写 contentPadding：首帧还是 0，量完才是真实高度。
    // 这里必须每次组合实时读取，不能 remember 冻结——否则首帧取到 0，Hero 会被钉在最顶、压住大标题。
    val heroTop = contentPadding.calculateTopPadding()
    var heroHeight by remember { mutableStateOf(180.dp) }
    var showDonate by remember { mutableStateOf(false) }
    var showLogDialog by remember { mutableStateOf(false) }
    val developerTitle = stringResource(R.string.about_developer)
    val projectTitle = stringResource(R.string.about_project)
    val supportTitle = stringResource(R.string.about_support)

    // 与 HyperNavBar 同一套算法：占位项还在第一个位置时，用它的滚动偏移算进度；
    // 占位项一旦滚出第一个位置，进度就封顶 1（Hero 已经彻底退场）。
    val scrollProgress by remember {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex > 0 -> 1f
                else -> {
                    val spacer = listState.layoutInfo.visibleItemsInfo
                        .firstOrNull { it.key == "logoSpacer" }
                    if (spacer != null && spacer.size > 0) {
                        (listState.firstVisibleItemScrollOffset.toFloat() / spacer.size)
                            .coerceIn(0f, 1f)
                    } else 0f
                }
            }
        }
    }
    val progress: () -> Float = { scrollProgress }

    Box(Modifier.fillMaxSize()) {
        // ── Hero：背景层，不滚动 ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = heroTop)
                .height(HeroTopAir + heroHeight + HeroBottomAir),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.onSizeChanged { with(density) { heroHeight = it.height.toDp() } },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 用我们自己的 app_icon，不用上游那种圆角块 + 前景图标。
                Image(
                    painter = painterResource(R.drawable.app_icon),
                    contentDescription = stringResource(R.string.desc_app_icon),
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(scheme.onSurface),
                    modifier = Modifier
                        .size(110.dp)
                        .graphicsLayer {
                            val p = stage(progress(), 0.35f, 0.50f)
                            alpha = 1f - p
                            scaleX = 1f - p * 0.05f
                            scaleY = 1f - p * 0.05f
                        }
                )
                Text(
                    text = stringResource(R.string.app_name),
                    fontSize = 31.sp,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    modifier = Modifier
                        .padding(top = 11.dp, bottom = 4.dp)
                        .graphicsLayer {
                            val p = stage(progress(), 0.20f, 0.35f)
                            alpha = 1f - p
                            scaleX = 1f - p * 0.05f
                            scaleY = 1f - p * 0.05f
                        }
                )
                Text(
                    text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                    fontSize = 13.sp,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val p = stage(progress(), 0.05f, 0.20f)
                            alpha = 1f - p
                            scaleX = 1f - p * 0.05f
                            scaleY = 1f - p * 0.05f
                        },
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }

        // ── 列表：透明底，滚上去时压住 Hero ──
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (LocalUiStyle.current == "material") {
                        // Material 折叠顶栏：沿用改动前的行为
                        LocalMaterialScrollBehavior.current?.let {
                            Modifier.nestedScroll(it.nestedScrollConnection)
                        } ?: Modifier
                    } else Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
                ),
            contentPadding = contentPadding
        ) {
            // 与 Hero 同高的占位项：卡片从这里开始，滚出时 Hero 正好淡完。
            item(key = "logoSpacer") {
                Spacer(Modifier.fillMaxWidth().height(HeroTopAir + heroHeight + HeroBottomAir))
            }

            // 顺序：作者在最上面，其次才是项目。
            groupTitle(developerTitle)
            groupCard {
                BasicComponent(
                    title = "Yuan",
                    summary = "@Killstar1124",
                    startAction = {
                        Image(
                            painter = painterResource(R.drawable.developer_yuan),
                            contentDescription = stringResource(R.string.desc_avatar),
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
                                    "https://github.com/Killstar1124".toUri()
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }

            groupTitle(projectTitle)
            groupCardRows(
                {
                // 隐私入口提前到项目组第一项，不必再往下翻（痛点 28）。
                ArrowPreference(
                    title = stringResource(R.string.route_privacy),
                    summary = stringResource(R.string.about_privacy_summary),
                    startAction = { LeadingIcon(AppIcons.shieldCheck) },
                    onClick = onOpenPrivacy
                )
                },
                {
                BasicComponent(
                    title = "GitHub",
                    summary = "Killstar1124/PreciseClock",
                    startAction = { LeadingIcon(painterResource(R.drawable.ic_brand_github)) },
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
                                    // 这一行写的是仓库名，点的就该是仓库，不是作者主页
                                    "https://github.com/Killstar1124/PreciseClock".toUri()
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
                },
                {
                CheckUpdateRow(
                    knownRelease = pendingRelease,
                    onNewRelease = onNewRelease,
                    autoCheckUpdate = autoCheckUpdate,
                    onAutoCheckChange = onAutoCheckChange
                )
                },
                {
                ArrowPreference(
                    title = stringResource(R.string.route_changelog),
                    summary = stringResource(R.string.about_changelog_summary),
                    startAction = { LeadingIcon(AppIcons.merge) },
                    onClick = onOpenChangelog
                )
                },
                {
                ArrowPreference(
                    title = stringResource(R.string.route_credits),
                    summary = stringResource(R.string.about_credits_summary),
                    startAction = { LeadingIcon(AppIcons.notes) },
                    onClick = onOpenCredits
                )
                },
            )

            groupTitle(supportTitle)
            groupCardRows(
                {
                ArrowPreference(
                    title = stringResource(R.string.donate_title),
                    summary = stringResource(R.string.donate_summary),
                    startAction = { LeadingIcon(AppIcons.heart) },
                    onClick = { showDonate = true }
                )
                },
                {
                ArrowPreference(
                    title = stringResource(R.string.about_onboarding_title),
                    summary = stringResource(R.string.about_onboarding_summary),
                    startAction = { LeadingIcon(AppIcons.bookmark) },
                    onClick = { prefs.onboardingShown = false }
                )
                },
                {
                ArrowPreference(
                    title = stringResource(R.string.about_log_title),
                    summary = stringResource(R.string.about_log_summary),
                    startAction = { LeadingIcon(AppIcons.report) },
                    onClick = { showLogDialog = true }
                )
                },
                {
                BasicComponent(
                    title = stringResource(R.string.about_feedback),
                    summary = stringResource(R.string.about_feedback_summary),
                    startAction = { LeadingIcon(AppIcons.reply) },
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
                                    // 反馈走 issue 列表，比丢到作者主页更能落地
                                    "https://github.com/Killstar1124/PreciseClock/issues".toUri()
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
                },
            )

            item {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) {
                    Text(
                        text = stringResource(R.string.about_footer),
                        style = styles.footnote2,
                        color = scheme.onSurfaceVariantSummary
                    )
                }
            }
        }

        DonateDialog(
            show = showDonate,
            monet = prefs.monet,
            onDismiss = { showDonate = false }
        )
        LogDialog(show = showLogDialog, onDismiss = { showLogDialog = false })
    }
}

/**
 * 检查更新：本应用是版本信息的家，这一行放在这里比塞进设置的「数据」组更像话。
 * 逻辑与之前一致：查 GitHub Releases 最新一条，比当前 versionName 新就提示。
 */
@Composable
private fun CheckUpdateRow(
    knownRelease: com.preciseclock.lh.data.Updater.Release?,
    onNewRelease: (com.preciseclock.lh.data.Updater.Release) -> Unit,
    autoCheckUpdate: Boolean,
    onAutoCheckChange: (Boolean) -> Unit
) {
    val ctx = LocalContext.current
    val strRes = LocalResources.current
    val scheme = appColors()
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val summary = when {
        checking -> stringResource(R.string.about_checking)
        knownRelease != null -> stringResource(R.string.about_update_available, knownRelease.tag)
        else -> stringResource(R.string.about_tap_to_check) // 「已是最新」时明确提示可点（痛点 26）
    }
    // 开关与手动检查相邻：都放在关于页这一张卡片里。
    SwitchPreference(
        title = stringResource(R.string.settings_auto_update_title),
        summary = stringResource(R.string.settings_auto_update_summary),
        checked = autoCheckUpdate,
        startAction = { LeadingIcon(AppIcons.refresh) },
        onCheckedChange = onAutoCheckChange
    )
    ArrowPreference(
        title = stringResource(R.string.about_check_update),
        summary = summary,
        startAction = { LeadingIcon(AppIcons.refresh) },
        endActions = {
            // 有未处理的新版本时，行尾标一个红点。
            if (knownRelease != null) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(scheme.error)
                )
            }
        },
        onClick = {
            if (checking) return@ArrowPreference
            checking = true
            scope.launch {
                try {
                    val res = com.preciseclock.lh.data.Updater.latest()
                    checking = false
                    val rel = res.getOrNull()
                    if (rel == null) {
                        Toast.makeText(
                            ctx,
                            strRes.getString(
                                R.string.about_update_failed,
                                res.exceptionOrNull()?.message
                                    ?: strRes.getString(R.string.about_network_error)
                            ),
                            Toast.LENGTH_LONG
                        ).show()
                    } else if (com.preciseclock.lh.data.Updater.isNewer(rel.tag, BuildConfig.VERSION_NAME)) {
                        // 有新版本：直接走规范更新对话框，不再叠“发现新版本”Toast（与弹窗重复）。
                        onNewRelease(rel)
                    } else {
                        Toast.makeText(
                            ctx,
                            strRes.getString(R.string.about_latest, rel.tag),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } catch (t: Throwable) {
                    checking = false
                    Toast.makeText(
                        ctx,
                        strRes.getString(
                            R.string.about_check_error,
                            "${t.javaClass.simpleName}: ${t.message}"
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    )
}
