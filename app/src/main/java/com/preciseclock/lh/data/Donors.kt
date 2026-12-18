package com.preciseclock.lh.data

// 捐赠名单：优先从网络拉取（每次进入页面自动刷新），失败回退本地内置常量。
// 网络源返回 JSON 数组，每项 {name,message,amount,date}；无后端时用内置 records 兜底。

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

data class Donor(
    val name: String,
    val message: String,
    val amount: String,
    val date: String,
)

object Donors {

    /**
     * 捐赠名单数据源：仓库根目录的 donors.json（静态文件，随 main 提交更新）。
     * 多个镜像依次尝试，任一成功即用；全部失败回退本地内置 records。
     * 页面每次进入都会重新拉取，维护者更新 donors.json 后无需发版即可同步。
     */
    private val REMOTE_URLS = listOf(
        "https://ghproxy.net/https://raw.githubusercontent.com/Killstar1124/PreciseClock/main/donors.json",
        "https://raw.githubusercontent.com/Killstar1124/PreciseClock/main/donors.json",
        "https://cdn.jsdelivr.net/gh/Killstar1124/PreciseClock@main/donors.json",
    )

    /** 本地内置记录；名单按 prepend 顺序维护，展示时倒序，最近支持排最前。 */
    private val records = listOf(
        Donor(
            name = "楠堃",
            message = "精准时间app做的很不错，挺实用的",
            amount = "¥ 5.00",
            date = "2026-12-17",
        ),
    )

    /**
     * 拉取最新名单。网络源未配置 / 请求失败 / 数据为空都回退本地内置。
     * 返回 (名单, 是否来自网络)，供界面标注刷新结果。
     */
    suspend fun fetch(): Pair<List<Donor>, Boolean> = withContext(Dispatchers.IO) {
        for (url in REMOTE_URLS) {
            val parsed = runCatching { fetchOne(url) }.getOrNull()
            if (!parsed.isNullOrEmpty()) return@withContext parsed to true
        }
        recentFirst() to false
    }

    private fun fetchOne(url: String): List<Donor> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
        }
        val body = try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
        val arr = JSONArray(body)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Donor(
                name = o.optString("name").trim(),
                message = o.optString("message").trim(),
                amount = o.optString("amount").trim(),
                date = o.optString("date").trim(),
            )
        }
    }

    /** 最近优先的本地名单。 */
    fun recentFirst(): List<Donor> = records.asReversed()

    /** 支持人数。 */
    val count: Int get() = records.size

    /** 累计金额文本；金额带 ¥ 前缀，这里只统计数字部分求和。 */
    val total: String
        get() {
            val sum = records.sumOf { r ->
                r.amount.filter { it.isDigit() || it == '.' }.toDoubleOrNull() ?: 0.0
            }
            return "¥ ${if (sum % 1.0 == 0.0) sum.toInt() else sum}"
        }
}
