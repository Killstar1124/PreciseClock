package com.preciseclock.lh.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.time.Clock
import com.preciseclock.lh.time.Sources
import com.preciseclock.lh.time.TimeEndpoint
import com.preciseclock.lh.ui.MButton as Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import com.preciseclock.lh.ui.MTextField as TextField
import com.preciseclock.lh.ui.MArrowPreference as ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 自定义时间源（事件源）。
 * 除了内置的平台，用户还可以自己填一个返回服务器时间的接口：
 * 名称 + URL + 可选的正则（第一条捕获组是 10 或 13 位时间戳）。
 * 不填正则时退化为读取 HTTP 响应头的 Date（秒级精度）。
 */
@Composable
fun CustomSourcePage(
    prefs: Prefs,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    backdrop: Backdrop?
) {
    val ctx = LocalContext.current
    val res = LocalResources.current
    val scheme = appColors()
    val styles = appTextStyles()

    var names by remember { mutableStateOf(Sources.custom.map { it.label }) }
    var editing by remember { mutableStateOf<String?>(null) }
    // 痛点 20：删除是不可撤销操作，单独入口 + 确认弹窗；编辑态第二个按钮统一改为「取消」。
    // 定义在此处以覆盖列表行与后面的确认弹窗（Kotlin 局部变量必须先声明后使用）。
    val pendingDelete = remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun reload() {
        Sources.loadCustom(ctx)
        names = Sources.custom.map { it.label }
    }

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupCard {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(
                    text = stringResource(R.string.custom_intro),
                    style = styles.footnote1,
                    color = scheme.onSurfaceVariantSummary
                )
            }
            if (names.isEmpty()) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        text = stringResource(R.string.custom_empty),
                        style = styles.body2,
                        color = scheme.onSurfaceVariantSummary
                    )
                }
            } else {
                Sources.custom.forEach { src ->
                    ArrowPreference(
                        title = src.label,
                        summary = src.url,
                        startAction = { LeadingIcon(AppIcons.link) },
                        endActions = {
                            Text(
                                text = stringResource(R.string.common_edit),
                                style = styles.body2,
                                color = scheme.primary,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Text(
                                text = stringResource(R.string.common_delete),
                                style = styles.body2,
                                color = scheme.error,
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .clickable { pendingDelete.value = src.id }
                            )
                        },
                        onClick = { editing = src.id }
                    )
                }
            }
        }

        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp)
            ) {
                Button(
                    onClick = { editing = "new" },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.custom_add)) }
            }
        }

        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text(
                    text = stringResource(R.string.custom_regex_hint),
                    style = styles.footnote2,
                    color = scheme.onSurfaceVariantSummary
                )
            }
        }
    }

    // 编辑弹窗常驻组合树、由 show 驱动进出场（GlassDialog 内部同样是 OverlayDialog）。
    // 以前写在 if (editing != null) 里、show 写死 true，关闭时整块被摘掉，退场动画直接跳过；
    // 现在记住最近一次编辑目标，editing 置空后仍拿它渲染，动画能播完。
    var lastEditing by remember { mutableStateOf<String?>(null) }
    editing?.let { lastEditing = it }
    val targetId = editing ?: lastEditing

    // 三个输入框只建一次；每次打开（或切到另一条）重置成该条目的现值，不沿用上次输入。
    val nameState = rememberTextFieldState()
    val urlState = rememberTextFieldState()
    val regexState = rememberTextFieldState()
    LaunchedEffect(targetId) {
        if (targetId != null) {
            val item = Sources.custom.firstOrNull { it.id == targetId }
            nameState.edit { replace(0, length, item?.label ?: "") }
            urlState.edit { replace(0, length, item?.url ?: "https://") }
            regexState.edit { replace(0, length, item?.regex ?: "") }
        }
    }

    val existing = Sources.custom.firstOrNull { it.id == targetId }

    // 痛点 19：正则保存前校验，失败给红字且不落盘；同时给一个「捕获组预览」。
    val patternText = regexState.text.toString()
    val compiledRegex = remember(patternText) {
        if (patternText.isBlank()) null else runCatching { Regex(patternText) }.getOrNull()
    }
    val regexInvalid = patternText.isNotBlank() && compiledRegex == null
    // 预览只匹配一段固定样例，纯本地计算，不发任何网络请求。
    val regexPreview = remember(patternText) {
        if (patternText.isBlank()) null else {
            val regex = runCatching { Regex(patternText) }.getOrNull()
            val sample = "{\"t\":\"1770000000123\"}"
            val m = regex?.find(sample)
            val captured = m?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() } ?: m?.value
            captured?.let { "1770000000123 / Date → ${it}" }
        }
    }

    GlassDialog(
        onDismissRequest = { editing = null },
        show = editing != null,
        backdrop = backdrop,
        title = if (existing == null) stringResource(R.string.custom_add)
        else stringResource(R.string.custom_dialog_edit),
        content = {
            // 外层列不滚动：取消（删除）/ 保存固定常驻底部，只有三个输入框所在区域可滑动。
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
            ) {
                Box(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        TextField(
                            state = nameState,
                            label = stringResource(R.string.custom_name_label),
                            useLabelAsPlaceholder = true,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        TextField(
                            state = urlState,
                            label = stringResource(R.string.custom_url_label),
                            useLabelAsPlaceholder = true,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        TextField(
                            state = regexState,
                            label = stringResource(R.string.custom_regex_label),
                            useLabelAsPlaceholder = true,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (regexInvalid) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.custom_regex_invalid),
                                style = styles.footnote2,
                                color = androidx.compose.ui.graphics.Color(0xFFE53935)
                            )
                        } else if (regexPreview != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.custom_regex_preview, regexPreview),
                                style = styles.footnote2,
                                color = scheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassDialogButton(
                        onClick = { editing = null },
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.common_cancel)) }
                    GlassDialogButton(
                        onClick = {
                            // 正则非法时不落盘，先把红字提示给用户（痛点 19）
                            if (regexInvalid) return@GlassDialogButton
                            val rawUrl = urlState.text.toString().trim()
                            // 空地址先拦下，免得存进去之后同步失败却看不出原因
                            if (rawUrl.isBlank()) {
                                android.widget.Toast.makeText(
                                    ctx,
                                    res.getString(R.string.source_url_blank),
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                return@GlassDialogButton
                            }
                            // 系统网络安全策略已禁止明文 HTTP（只给拼多多接口留了例外），
                            // 这里提前拦下，免得存进去之后同步失败却看不出原因
                            if (rawUrl.startsWith("http://", ignoreCase = true)) {
                                android.widget.Toast.makeText(
                                    ctx,
                                    res.getString(R.string.source_https_only),
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                return@GlassDialogButton
                            }
                            if (existing != null) {
                                val list = Sources.custom.toMutableList()
                                val i = list.indexOfFirst { it.id == existing.id }
                                if (i >= 0) {
                                    list[i] = existing.copy(
                                        label = nameState.text.toString().ifBlank { existing.label },
                                        url = rawUrl,
                                        regex = regexState.text.toString().ifBlank { null }
                                    )
                                }
                                Sources.saveCustom(ctx, list)
                            } else {
                                // id 用随机短后缀并与本地已有源去重，避免同一毫秒连建两条撞 id
                                val used = Sources.custom.map { it.id }.toMutableSet()
                                var suffix = java.util.UUID.randomUUID().toString().replace("-", "").take(6)
                                var n = 1
                                while ("custom_$suffix" in used) suffix = "${suffix}_${n++}"
                                val list = Sources.custom + TimeEndpoint(
                                    id = "custom_$suffix",
                                    label = nameState.text.toString().ifBlank { res.getString(R.string.source_custom) },
                                    url = rawUrl,
                                    regex = regexState.text.toString().ifBlank { null },
                                    custom = true
                                )
                                Sources.saveCustom(ctx, list)
                            }
                            reload()
                            editing = null
                        },
                        modifier = Modifier.weight(1f),
                        role = GlassDialogButtonRole.Primary
                    ) { Text(stringResource(R.string.common_save)) }
                }
            }
        }
    )

    // 删除确认（参考 EventPage.kt）：常驻组合树、由状态驱动进出场；
    // 即使编辑弹窗还在，确认弹窗作为另一个 dialog 叠在上面。
    AppDialog(
        show = pendingDelete.value != null,
        title = stringResource(R.string.custom_delete_title),
        onDismissRequest = { pendingDelete.value = null }
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(
                    R.string.custom_delete_message,
                    Sources.custom.firstOrNull { it.id == pendingDelete.value }?.label.orEmpty()
                ),
                style = styles.footnote1,
                color = scheme.onSurfaceVariantSummary
            )
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { pendingDelete.value = null }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_cancel))
                }
                Button(
                    onClick = {
                        pendingDelete.value?.let { id ->
                            Sources.saveCustom(ctx, Sources.custom.filterNot { it.id == id })
                            // 清掉该源残留校准，避免跟着备份走；若删的是当前源，
                            // 必须同时 Clock.select 切到系统时间，否则时钟仍指向已删源。
                            Clock.forget(id)
                            if (prefs.sourceId == id) {
                                prefs.sourceId = Sources.SYSTEM.id
                                Clock.select(Sources.SYSTEM.id)
                            }
                            reload()
                        }
                        pendingDelete.value = null
                        editing = null
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.common_delete)) }
            }
        }
    }
}
