package com.eta.preciseclock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.time.Sources
import com.eta.preciseclock.time.TimeEndpoint
import com.eta.preciseclock.time.TimeFmt
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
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
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles

    var names by remember { mutableStateOf(Sources.custom.map { it.label }) }
    var editing by remember { mutableStateOf<String?>(null) }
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

    // 编辑弹窗：独立窗口，本身就在录制层之外
    val current = editing
    if (current != null) {
        val existing = Sources.custom.firstOrNull { it.id == current }
        val name = remember(current) { TextFieldState(existing?.label ?: "") }
        val url = remember(current) { TextFieldState(existing?.url ?: "https://") }
        val regex = remember(current) { TextFieldState(existing?.regex ?: "") }

        GlassDialog(
            onDismissRequest = { editing = null },
            show = true,
            backdrop = backdrop,
            title = if (existing == null) stringResource(R.string.custom_add)
            else stringResource(R.string.custom_dialog_edit),
            content = {
                TextField(
                    state = name,
                    label = stringResource(R.string.custom_name_label),
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                TextField(
                    state = url,
                    label = stringResource(R.string.custom_url_label),
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                TextField(
                    state = regex,
                    label = stringResource(R.string.custom_regex_label),
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassDialogButton(
                        onClick = {
                            if (existing != null) {
                                Sources.saveCustom(
                                    ctx,
                                    Sources.custom.filter { it.id != existing.id }
                                )
                                reload()
                            }
                            editing = null
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (existing == null) stringResource(R.string.common_cancel) else stringResource(R.string.common_delete)) }
                    GlassDialogButton(
                        onClick = {
                            if (existing != null) {
                                val list = Sources.custom.toMutableList()
                                val i = list.indexOfFirst { it.id == existing.id }
                                if (i >= 0) {
                                    list[i] = existing.copy(
                                        label = name.text.toString().ifBlank { existing.label },
                                        url = url.text.toString(),
                                        regex = regex.text.toString().ifBlank { null }
                                    )
                                }
                                Sources.saveCustom(ctx, list)
                            } else {
                                val list = Sources.custom + TimeEndpoint(
                                    id = "custom_" + System.currentTimeMillis(),
                                    label = name.text.toString().ifBlank { ctx.getString(R.string.source_custom) },
                                    url = url.text.toString(),
                                    regex = regex.text.toString().ifBlank { null },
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
        )
    }
}
