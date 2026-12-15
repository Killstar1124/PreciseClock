package com.preciseclock.lh.ui

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.preciseclock.lh.R
import com.preciseclock.lh.data.PoetryRepo
import com.preciseclock.lh.data.Prefs
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.PaddingValues
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import com.preciseclock.lh.ui.MArrowPreference as ArrowPreference
import com.preciseclock.lh.ui.MSwitchPreference as SwitchPreference
import com.preciseclock.lh.ui.MDropdownPreference as DropdownPreference

/**
 * 诗词设置页：来源（今日诗词 API / 本地）、显示开关、API 地址、出处显隐、立即换一句。
 * 用 M 系列组件，Miuix / MD3 两套风格自动适配。
 */
@Composable
fun PoetryPage(
    prefs: Prefs,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var showApiDialog by remember { mutableStateOf(false) }
    val sourceLabels = listOf(
        stringResource(R.string.poetry_source_jinrishici),
        stringResource(R.string.poetry_source_local),
    )
    val fallbackText = stringResource(R.string.poetry_source_local)
    val tPoetry = stringResource(R.string.poetry_source_title)

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupCard {
            SwitchPreference(
                title = stringResource(R.string.poetry_show_title),
                summary = stringResource(R.string.poetry_show_summary),
                checked = prefs.showHomePoetry,
                startAction = { LeadingIcon(AppIcons.notes) },
                onCheckedChange = { prefs.showHomePoetry = it }
            )
            DropdownPreference(
                title = tPoetry,
                summary = stringResource(R.string.poetry_source_summary),
                startAction = { LeadingIcon(AppIcons.refresh) },
                items = sourceLabels,
                selectedIndex = if (prefs.poetrySource == "jinrishici") 0 else 1,
                onSelectedIndexChange = {
                    prefs.poetrySource = if (it == 0) "jinrishici" else "local"
                }
            )
            SwitchPreference(
                title = stringResource(R.string.poetry_origin_title),
                summary = stringResource(R.string.poetry_origin_summary),
                checked = prefs.poetryShowOrigin,
                startAction = { LeadingIcon(AppIcons.notes) },
                onCheckedChange = { prefs.poetryShowOrigin = it }
            )
        }

        groupCard {
            ArrowPreference(
                title = stringResource(R.string.poetry_api_title),
                summary = prefs.poetryApi,
                startAction = { LeadingIcon(AppIcons.link) },
                onClick = { showApiDialog = true }
            )
            ArrowPreference(
                title = stringResource(R.string.poetry_refresh_title),
                summary = stringResource(R.string.poetry_refresh_summary),
                startAction = { LeadingIcon(AppIcons.refresh) },
                onClick = {
                    scope.launch {
                        val poem = if (prefs.poetrySource == "jinrishici") {
                            PoetryRepo.fetch(prefs.poetryApi)
                        } else PoetryRepo.local()
                        val msg = if (poem != null) poem.content.take(40)
                        else fallbackText
                        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                        // 递增 revision 让首页诗词卡重新加载
                        prefs.showHomePoetry = !prefs.showHomePoetry
                        prefs.showHomePoetry = !prefs.showHomePoetry
                    }
                }
            )
        }
    }

    InputDialog(
        show = showApiDialog,
        title = stringResource(R.string.poetry_api_title),
        initial = prefs.poetryApi,
        label = stringResource(R.string.poetry_api_title),
        summary = stringResource(R.string.poetry_api_summary),
        onDismiss = { showApiDialog = false },
        onConfirm = { text ->
            val v = text.trim()
            if (v.startsWith("http://") || v.startsWith("https://")) {
                prefs.poetryApi = v
                true
            } else false
        }
    )
}
