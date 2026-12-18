package com.preciseclock.lh.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 一句话：诗句 + 出处，复用 PoetryRepo 里的数据结构。 */
private typealias Poem = PoetryRepo.Poem

/**
 * 一言的全局单一数据源。
 *
 * 首页卡片和设置页「换一句」都订阅这里，解决以前「换句按钮弹 Toast 但首页不变」的问题：
 * - [current] 是订阅式状态，显示层读到它，任何地方 refresh 都会同步更新；
 * - [refresh] 强制重新获取（联网或本地），结果写回 current 并弹 Toast 由调用方处理；
 * - 联网源带 60 秒时间窗缓存：频繁切回首页不会反复打 API（今日诗词有 IP 限流）；
 * - 本地源记录上一句，random 时排除，避免连点抽到同一句看起来「没反应」。
 *
 * 全部状态（缓存、lastLocal、写回）用一把 [Mutex] 串行化：多处（首页点击、设置页换句、
 * 切页自动刷新）都可能并发调用 refresh，串行化同时解决乱序写、lastLocal 竞态、
 * 缓存击穿三个问题。
 */
@android.annotation.SuppressLint("StaticFieldLeak")
object PoemStore {

    private val _current = MutableStateFlow<Poem?>(null)
    val current: StateFlow<Poem?> = _current

    /** 联网结果缓存时间戳与内容；仅缓存成功结果。 */
    private var cachedAt = 0L
    private var cachedUrl = ""
    private var cachedPoem: Poem? = null
    // 一言以天为单位变化，30 分钟内复用缓存足够。冷启动几秒内不会重新请求，
    // 避免"先显示随机占位句、几秒后网络句覆盖"的跳变。
    private const val CACHE_TTL_MS = 30 * 60_000L

    private var lastLocal: String? = null

    private val mutex = Mutex()

    private const val PREFS = "precise_clock_poem"
    private const val K_CONTENT = "content"
    private const val K_TITLE = "title"
    private const val K_AUTHOR = "author"
    private const val K_DYNASTY = "dynasty"
    private const val K_AT = "at"
    private const val K_URL = "url"

    // 存的是 applicationContext（进程级），与单例同生命周期，不构成泄漏。
    @android.annotation.SuppressLint("StaticFieldLeak")
    private var appCtx: Context? = null

    /**
     * 进程启动时调用：从磁盘读回上次的一言与缓存时间戳。
     * 这样冷启动首页直接显示上次的句子，缓存未过期就不再发网络请求，不会跳变。
     */
    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        val sp = appCtx!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val content = sp.getString(K_CONTENT, null) ?: return
        cachedPoem = Poem(
            content = content,
            title = sp.getString(K_TITLE, null),
            author = sp.getString(K_AUTHOR, null),
            dynasty = sp.getString(K_DYNASTY, null),
        )
        cachedAt = sp.getLong(K_AT, 0L)
        cachedUrl = sp.getString(K_URL, "") ?: ""
        _current.value = cachedPoem
    }

    /** 成功拿到句子后写盘，供下次冷启动直接显示。 */
    private fun persist(poem: Poem, url: String, at: Long) {
        val ctx = appCtx ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(K_CONTENT, poem.content)
            putString(K_TITLE, poem.title)
            putString(K_AUTHOR, poem.author)
            putString(K_DYNASTY, poem.dynasty)
            putLong(K_AT, at)
            putString(K_URL, url)
        }
    }

    /** 快速取 display：没加载过就回退本地一句。 */
    fun display(): Poem = _current.value ?: PoetryRepo.local()

    /**
     * 刷新一言。
     *
     * @param online 是否走联网；false 用本地内置。
     * @param apiUrl 联网地址。
     * @param force true 强制重新获取（换句按钮）；false 走缓存时间窗（切页回来）。
     * @return 最新的一句；失败返回 null（调用方决定提示）。
     */
    suspend fun refresh(online: Boolean, apiUrl: String, force: Boolean = false): Poem? =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val poem = if (online) {
                    val cached = cachedPoem
                    if (!force && cached != null &&
                        cachedUrl == apiUrl &&
                        System.currentTimeMillis() - cachedAt < CACHE_TTL_MS
                    ) {
                        cached
                    } else {
                        val fetched = PoetryRepo.fetch(apiUrl)
                        if (fetched != null) {
                            val now = System.currentTimeMillis()
                            cachedAt = now
                            cachedUrl = apiUrl
                            cachedPoem = fetched
                            persist(fetched, apiUrl, now)
                        }
                        fetched
                    }
                } else {
                    // 本地源同样尊重 force：切页自动刷新(force=false)时若已有句子就沿用，
                    // 只有手动换句(force=true)才真正 random，避免每次切回首页句子都变。
                    if (!force && _current.value != null) {
                        _current.value
                    } else {
                        PoetryRepo.local(exclude = lastLocal).also { lastLocal = it.content }
                    }
                }
                if (poem != null) _current.value = poem
                poem
            }
        }

    /** 改了来源/地址后清掉联网缓存，让下次进入首页能立刻拿到新源的句子。 */
    fun invalidateNetworkCache() {
        cachedAt = 0L
        cachedUrl = ""
        cachedPoem = null
        // 磁盘缓存也清掉时间戳，否则冷启动 init 又把旧句读回来当有效缓存。
        appCtx?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit {
            putLong(K_AT, 0L)
            putString(K_URL, "")
        }
    }
}
