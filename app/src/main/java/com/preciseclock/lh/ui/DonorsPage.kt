package com.preciseclock.lh.ui

// 捐赠名单整页：版式参考 HyperIsland 的 DonorsPage——
// 顶部致谢卡（人数 + 累计金额），下面名单，每行 = 昵称/留言 + 金额/日期，行间细分割线。
// 数据来自本地内置的 Donors 常量表（无站点后端），最近优先。

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Donors
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text

@Composable
fun DonorsPage(
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
) {
    val scheme = appColors()
    val styles = appTextStyles()
    // 名单由 App 启动时每天刷新一次（Donors.refreshIfNewDay），页面只订阅结果只读显示。
    // 不再每次进入页面都拉，避免一天内重复请求；列表为空说明还没拉到过（失败或首次）。
    val donors by Donors.list.collectAsState()
    val loading = donors.isEmpty()
    val tThanks = stringResource(R.string.donation_list_thanks)
    val tList = stringResource(R.string.donation_list)
    // 统计基于当前展示的名单，而不是写死本地常量，网络名单更新后人数/金额同步。
    val totalText = remember(donors) {
        val sum = donors.sumOf { r -> r.amount.filter { it.isDigit() || it == '.' }.toDoubleOrNull() ?: 0.0 }
        "¥ ${if (sum % 1.0 == 0.0) sum.toInt() else sum}"
    }
    val tSummary = stringResource(R.string.donation_list_summary, donors.size, totalText)
    val tAnonymous = stringResource(R.string.donation_anonymous)

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        // 致谢卡
        groupCard {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
                Text(text = tThanks, style = styles.body1, color = scheme.onSurface, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(text = tSummary, style = styles.body2, color = scheme.onSurfaceVariantSummary)
            }
        }

        groupTitle(tList)
        groupCard {
            when {
                loading -> Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
                    Text(text = stringResource(R.string.donation_loading), style = styles.body2, color = scheme.onSurfaceVariantSummary)
                }
                donors.isEmpty() -> Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
                    Text(text = stringResource(R.string.donation_load_failed), style = styles.body2, color = scheme.onSurfaceVariantSummary)
                }
                else -> donors.forEachIndexed { index, donor ->
                    DonorRow(donor, tAnonymous, scheme, styles)
                    if (index != donors.lastIndex) DonorDivider()
                }
            }
        }
    }
}

@Composable
private fun DonorRow(
    donor: com.preciseclock.lh.data.Donor,
    anonymous: String,
    scheme: AppColors,
    styles: AppTextStyles,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 13.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            val name = donor.name.trim()
            Text(
                text = if (name.isEmpty() || name == "?") anonymous else name,
                style = styles.body1,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = scheme.onSurface,
            )
            if (donor.message.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = donor.message.trim(),
                    style = styles.body2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(text = donor.amount, style = styles.body1, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            if (donor.date.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(text = donor.date, style = styles.footnote1, color = scheme.onSurfaceVariantSummary)
            }
        }
    }
}

@Composable
private fun DonorDivider() {
    Box(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp).height(1.dp)
            .background(appColors().outline)
    )
}
