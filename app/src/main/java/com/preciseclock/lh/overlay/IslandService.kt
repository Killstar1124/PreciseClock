package com.preciseclock.lh.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.preciseclock.lh.MainActivity
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Events
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.time.Clock
import com.preciseclock.lh.time.Sources
import com.preciseclock.lh.time.TimeFmt
import com.preciseclock.lh.time.labelText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 超级岛（Island）模式。
 *
 * 实现方式对照同类时钟应用（Live Clock）：**不挂悬浮窗、不写焦点通知参数**，
 * 就是一条普通的高优先级常驻前台通知，靠 MIUI 的「推广常驻通知（promoted ongoing）」
 * 机制被 SystemUI 收进状态栏胶囊：
 *
 * - 胶囊左侧图标 = 通知的 [Notification.Builder.setSmallIcon]；
 * - 右侧时间写进 title，左侧文字 / 时间源写进 contentText；
 * - extras 里塞 `android.requestPromotedOngoing = true` 与
 *   `android.shortCriticalText = 时间文本`，分类取 `status`。
 *
 * 刷新策略：每秒检查一次，但**只有格式化后的文本真的变了才 notify**。
 * 岛上每次更新都要过 SystemUI 的通知管线，重复推同样的内容只会让动画排队、看起来更卡。
 */
class IslandService : Service() {

    companion object {
        const val ACTION_START = "com.preciseclock.lh.island.START"
        const val ACTION_STOP = "com.preciseclock.lh.island.STOP"
        private const val CHANNEL_ID = "clock_island"
        private const val NOTIFY_ID = 1002

        /** 通知管线提前量（ms）：对照 Live Clock 的 f894j=240+20，让岛上秒数与真实时间对齐。 */
        private const val ISLAND_LEAD_MS = 260L

        /** 岛左侧自定义文字最多保留的字数，超出由 [islandLeft] 截断，避免挤掉右侧时间。 */
        private const val ISLAND_LEFT_MAX = 12

        /** 「岛图标大小」滑杆的两端（dp），用来把滑杆换算成图标在槽位里的占比。 */
        private const val ISLAND_ICON_SIZE_MIN = 12
        private const val ISLAND_ICON_SIZE_MAX = 28

        /** 合成图标位图的画布边长（px），够系统缩放用 */
        private const val PIC_CANVAS = 64

        /** 自定义图标连续渲染失败多少次后退到内置资源图标 */
        private const val ICON_FAIL_LIMIT = 3

        /** 服务当前是否活着：用来避免在已运行时重复 start，也避免前后台来回切反复拉起。 */
        @Volatile
        var alive = false
            private set

        // 弱引用持有自身：静态字段强引用 Service 会被 lint 判为 Context 泄漏；
        // 服务销毁后引用自然被回收，refreshGate 取不到就直接跳过。
        private var instanceRef: java.lang.ref.WeakReference<IslandService>? = null

        fun start(ctx: Context) {
            val i = Intent(ctx, IslandService::class.java).setAction(ACTION_START)
            ctx.startForegroundService(i)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, IslandService::class.java))
        }

        /**
         * 实时查询服务是否真的在跑（对照 Live Clock 的 m482a）。
         * 不用 alive 静态布尔：进程/通知被系统回收时该布尔可能残留 true。
         */
        fun isRunning(ctx: Context): Boolean {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE)
                as? android.app.ActivityManager ?: return alive
            return runCatching {
                am.getRunningServices(Int.MAX_VALUE).any {
                    it.service.className == IslandService::class.java.name
                }
            }.getOrDefault(alive)
        }

        /** 前后台切换后立刻按闸门重推一次，不等秒级 tick。 */
        fun refreshGate() {
            instanceRef?.get()?.let { it.lastSub = ""; it.push() }
        }

        /**
         * 事件变更（新增/激活/编辑/删除）后主动刷新：
         * 服务在跑就立刻重推；服务没跑就按开关拉起。
         * 之前只靠秒级 ticker，激活后马上退出应用时岛还停在旧内容，
         * 得再次进应用触发 onStart 才刷新。
         */
        fun refreshEvent(ctx: Context) {
            val inst = instanceRef?.get()
            if (inst != null) {
                inst.lastSub = ""
                inst.push()
                return
            }
            val p = Prefs.get(ctx)
            if (p.overlayOn && p.islandOn) {
                runCatching { start(ctx) }
                    .onFailure { com.preciseclock.lh.CrashReporter.note(ctx, "island/refresh-start", it) }
            }
        }
    }

    private lateinit var prefs: Prefs

    /** 应用内语言包裹后的 Context 缓存（切换语言后重建一次） */
    private var uiLang: String? = null
    private var uiCtx: Context? = null

    /**
     * 按应用内所选语言包裹过的 Context：Service 不走 attachBaseContext，
     * 直接用 this.getString 拿到的是系统语言，和站内切换的语言对不上。
     */
    private fun ui(): Context {
        val lang = prefs.appLang
        if (uiCtx == null || uiLang != lang) {
            uiCtx = com.preciseclock.lh.LocaleHelper.wrap(this, lang)
            uiLang = lang
        }
        return uiCtx!!
    }

    // 对照 Live Clock 的 HandlerThread("ClockUpdateThread")：岛的秒级刷新放到独立线程，
    // 避免主线程被悬浮窗毫秒重绘 / 液态玻璃逐帧合成占满时 postDelayed 被推迟、岛上秒数滞后。
    private var updateThread: android.os.HandlerThread? = null
    private var updateHandler: Handler? = null
    private var ticker: Runnable? = null
    private var scope: CoroutineScope? = null
    private var lastSub = ""
    private val pushLock = Any()

    /**
     * startForeground 是否已经成功调用过。
     * 用 startForegroundService 拉起的服务，如果没调 startForeground 就 stopSelf，
     * 系统会抛 RemoteServiceException 直接把进程崩掉；所以关闭请求要等前台通知落定再执行。
     */
    private var foregroundStarted = false
    private var pendingStop = false

    // 自定义岛图标按「路径 + 文件修改时间/长度」缓存：push 每秒都可能触发，不能每次都重新渲染矢量 / 解码图片。
    // 仅记路径时，换图若覆盖同一路径会复用旧位图，因此文件变了（lastModified/长度变化）必须重新解码。
    private var iconSig: String? = null
    private var iconBmp: android.graphics.Bitmap? = null

    /** 自定义图标连续渲染失败次数；到阈值后退到内置资源图标，避免每秒重解一张坏图把内存打爆 */
    private var iconFailures = 0
    private var iconFallback = false
    private var fallbackKey: String? = null

    override fun onCreate() {
        super.onCreate()
        alive = true
        RuntimeState.islandServiceAlive = true
        instanceRef = java.lang.ref.WeakReference(this)
        // 顺序很关键：系统只给 startForegroundService 之后很短的时间窗口，
        // 逾时会异步抛 ForegroundServiceDidNotStartInTimeException 直接崩掉进程。
        // 所以这里先用「不依赖任何设置」的通道和最简通知把前台身份立起来，
        // 再去读设置、拼真正的岛内容。
        createChannel()
        foregroundStarted = runCatching { startForeground(NOTIFY_ID, minimal()) }
            .onFailure { com.preciseclock.lh.CrashReporter.note(this, "island/startForeground", it) }
            .isSuccess
        prefs = Prefs.get(this)
        Clock.applyPrefs(prefs)
        // 前台身份已立，再推一次真实内容（图标、标题、副行都按设置来）
        runCatching { push() }
            .onFailure { com.preciseclock.lh.CrashReporter.note(this, "island/firstPush", it) }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            s.launch {
                prefs.revision.collect {
                    Clock.applyPrefs(prefs)
                    // 兜底自检：总开关或岛开关已关，就自己收掉，避免关闭链路漏停导致岛残留。
                    // 但必须等前台通知已经挂上（见 pendingStop），否则会撞「没调 startForeground」的崩溃。
                    if (!prefs.overlayOn || !prefs.islandOn) {
                        requestStop()
                        return@collect
                    }
                    // 设置改了（格式/时间源/是否显示延迟）要强制重推一次
                    lastSub = ""
                    push()
                }
            }
        }
    }

    /** 关闭请求：前台通知已挂上就直接收，没挂上就等 onStartCommand 挂完再收。 */
    private fun requestStop() {
        if (foregroundStarted) stopSelf() else pendingStop = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            // 通知里的「关闭」不只停服务，还要把设置开关同步关掉；
            // 否则 prefs.islandOn 仍是 true，重启应用或下次刷新时岛会被重新拉起。
            prefs.islandOn = false
            RuntimeState.islandVisible = false
            // 没挂上前台通知就直接 stopSelf 会被系统当成「起了服务却没 startForeground」而崩进程
            if (foregroundStarted) stopSelf()
            return START_NOT_STICKY
        }
        // 兜底：onCreate 里的 startForeground 万一抛过，这里必须补上。
        // 补不上也不能 stopSelf —— 那正是 ForegroundServiceDidNotStartInTimeException 的来源。
        if (!foregroundStarted) {
            foregroundStarted = runCatching { startForeground(NOTIFY_ID, minimal()) }
                .onFailure { com.preciseclock.lh.CrashReporter.note(this, "island/startForeground-retry", it) }
                .isSuccess
            if (!foregroundStarted) return START_STICKY
        }
        // onCreate 里的前台通知已挂上；这里只负责确认开关状态并刷新一次内容。
        if (pendingStop || !prefs.overlayOn || !prefs.islandOn) {
            stopSelf()
            return START_NOT_STICKY
        }
        lastSub = ""
        push()
        startTicker()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startTicker() {
        stopTicker()
        if (updateThread == null) {
            updateThread = android.os.HandlerThread("IslandUpdateThread").apply { start() }
            updateHandler = Handler(updateThread!!.looper)
        }
        val h = updateHandler ?: return
        val r = object : Runnable {
            override fun run() {
                // 一秒一跳的循环里任何异常都不能漏出去：这里抛出去就是整个进程崩溃。
                runCatching { push() }
                    .onFailure { com.preciseclock.lh.CrashReporter.note(this@IslandService, "island/tick", it) }
                h.postDelayed(this, nextTickDelay())
            }
        }
        ticker = r
        // 对齐到下一个整秒前 ISLAND_LEAD_MS 推送，让通知在跳秒前到达 SystemUI，
        // 对照 Live Clock RunnableC0043b5 的整秒边界算法。
        h.postDelayed(r, nextTickDelay())
    }

    /** 距离下一次「整秒前提前量」的毫秒数，钳制在 10~1000ms。 */
    private fun nextTickDelay(): Long {
        // 与悬浮窗同源：按校正后的时间算下一次整秒，而不是系统时钟，
        // 否则系统时钟偏几百毫秒时，岛上跳秒会明显早于真实整秒
        val now = Clock.now
        val delay = ((now / 1000L + 1L) * 1000L - ISLAND_LEAD_MS) - now
        return delay.coerceIn(10L, 1000L)
    }

    private fun stopTicker() {
        ticker?.let { updateHandler?.removeCallbacks(it) }
        ticker = null
    }

    /**
     * 岛上跟随「时间格式」设置，但要把毫秒那段去掉。
     *
     * 岛每次更新都要过 SystemUI 的通知管线（百毫秒级、还会排队），
     * 毫秒位根本跟不上，硬塞只会看到「每次跳一大截」的假毫秒 —— 那才是真正的误导。
     * 所以规则是：格式串里除毫秒外的部分照用，毫秒一律丢弃；丢掉后什么都不剩就退回 HH:mm:ss。
     */
    private fun islandTime(): String {
        val pattern = stripMillis(prefs.format).ifBlank { "HH:mm:ss" }
        // 对照 Live Clock 的 m479c()：SystemUI 通知管线有百毫秒级延迟，
        // 加固定提前量补偿，让岛上显示的秒数与实际时间对齐。
        return TimeFmt.format(Clock.now + ISLAND_LEAD_MS, pattern)
    }

    /** 去掉 SimpleDateFormat 格式串里的毫秒段（SSS / SS / S 及其前面的点） */
    private fun stripMillis(pattern: String): String =
        pattern.replace(Regex("[.:]?S+"), "").trim()

    /** 当前展示的倒计时事件；过期后自动失效，回落到当前时间。 */
    private fun activeEvent() = Events.active(Clock.now)

    /**
     * 岛左侧：有倒计时事件显示事件名；普通时间优先用「超级岛左自定义」，
     * 没开自定义则显示时间源名。
     */
    private fun islandLeft(): String {
        activeEvent()?.let { return it.title.ifBlank { ui().getString(R.string.event_default_title) } }
        if (prefs.islandContentOn && prefs.islandLeftText.isNotBlank()) {
            val raw = prefs.islandLeftText.trim()
            return if (raw.length > ISLAND_LEFT_MAX) raw.take(ISLAND_LEFT_MAX) + "…" else raw
        }
        val source = Sources.byId(Clock.currentId).labelText(ui())
        return if (source.length > ISLAND_LEFT_MAX) source.take(ISLAND_LEFT_MAX) + "…" else source
    }

    /** 岛右侧：有倒计时事件显示剩余时长；普通时间用「超级岛右自定义格式」或当前时间。 */
    private fun islandText(): String {
        // 倒计时用真实 Clock.now，不加 ISLAND_LEAD_MS：lead 是给「推送时机」和「当前时间显示」
        // 补偿 SystemUI 通知管线延迟用的，叠到倒计时上会让岛上比悬浮窗提前 260ms 归零，
        // 两者到点不一致。倒计时是「目标时刻 − 现在时刻」，必须和悬浮窗同源计算。
        activeEvent()?.let { return Events.countdownText(it.targetMillis, Clock.now) }
        if (prefs.islandContentOn) {
            val pattern = stripMillis(prefs.islandRightPattern)
            // 与普通时间 islandTime() 用同一基准：推送被安排在整秒前 ISLAND_LEAD_MS，
            // 这里也要 +ISLAND_LEAD_MS 才显示目标整秒。裸 Clock.now 会慢一拍、
            // 在切到自定义右格式时看到秒数回退一格。
            if (pattern.isNotBlank()) return TimeFmt.format(Clock.now + ISLAND_LEAD_MS, pattern)
        }
        return islandTime()
    }

    /** 文本没变就不推：岛上每次更新都要过 SystemUI 的通知管线，白推只会让动画排队。 */
    private fun push() = synchronized(pushLock) {
        // 对照 Live Clock：没有「应用在前台就收起岛」的闸门，岛始终按真实状态推送。
        // 之前用 AppGate 收起 + 退后台恢复，状态切换慢半拍时会出现「慢几十秒才出来」。
        val text = islandText()
        val label = islandLeft()
        // 事件名在 title 位、倒计时在 shortCriticalText 位，任一变化都要触发刷新
        val signature = (activeEvent()?.title ?: "") + "|" + label + "|" + subtitle() + "|" + text
        if (signature == lastSub) return@synchronized
        lastSub = signature
        // 岛通知实际推到 SystemUI 才算可见（进程被回收时通知也会一起消失）。
        RuntimeState.islandVisible = true
        runCatching {
            // 复用 signature 已算好的 text/label，避免 build() 再取一次 Clock.now
            // 跨越整秒时推的文本与 signature 不一致（signature 挡掉本该跳的那一秒）。
            getSystemService(NotificationManager::class.java).notify(NOTIFY_ID, build(text, label))
        }.onFailure { com.preciseclock.lh.CrashReporter.note(this, "island/notify", it) }
    }

    private fun subtitle(): String = buildString {
        append(Sources.byId(Clock.currentId).labelText(ui()))
        if (prefs.showRtt) {
            append(" · ")
            append(Clock.rttMs)
            append("ms")
        }
    }

    private fun contentIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun stopIntent(): PendingIntent = PendingIntent.getService(
        this,
        1,
        Intent(this, IslandService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    // ---------- 通知图标（smallIcon） ----------

    /** 内置图标对应的矢量资源；自定义与未知都先当钟表。 */
    private fun islandIconRes(): Int = when (prefs.islandIcon) {
        "calendar" -> R.drawable.ic_island_calendar
        "globe" -> R.drawable.ic_island_globe
        "alarm" -> R.drawable.ic_island_alarm
        "timer" -> R.drawable.ic_island_timer
        "hourglass" -> R.drawable.ic_island_hourglass
        "flag" -> R.drawable.ic_island_flag
        else -> R.drawable.ic_island_clock
    }

    /**
     * 滑杆值 → 图标在槽位里的填充比例。槽位尺寸固定，最小留 45% 的透明边（12dp ≈ 55% 填充，
     * 28dp 正好填满槽位，再大就会被系统裁掉，所以上限锁在 1.0）。
     */
    private fun iconFillRatio(sizeDp: Int): Float {
        val v = sizeDp.coerceIn(ISLAND_ICON_SIZE_MIN, ISLAND_ICON_SIZE_MAX)
        val t = (v - ISLAND_ICON_SIZE_MIN).toFloat() / (ISLAND_ICON_SIZE_MAX - ISLAND_ICON_SIZE_MIN)
        return 0.55f + 0.45f * t
    }

    /** 通知图标：优先用合成好的位图（可随滑杆调占比 / 用自定义图），失败回退内置资源。 */
    private fun smallIcon(): Icon {
        fittedIcon()?.let { bmp ->
            runCatching { Icon.createWithBitmap(bmp) }.getOrNull()?.let { return it }
        }
        return Icon.createWithResource(this, islandIconRes())
    }

    /**
     * 按「图标类型 + 占比 + 自定义文件指纹」缓存合成好的位图：
     * push 每秒都可能触发，不能每次都重新渲染矢量 / 解码图片。
     */
    private fun fittedIcon(): android.graphics.Bitmap? {
        val icon = prefs.islandIcon
        val path = if (icon == "custom") prefs.islandIconPath else ""
        val iconKey = "$icon|$path"
        // 换了图标类型或文件路径，之前的失败计数和降级状态一并清掉
        if (fallbackKey != iconKey) {
            fallbackKey = iconKey
            iconFailures = 0
            iconFallback = false
        }
        if (iconFallback) return null
        val frac = iconFillRatio(prefs.islandIconSize)
        val stamp = if (icon == "custom") {
            val f = java.io.File(path)
            if (f.isFile && f.length() > 0L) f.lastModified() * 31L + f.length() else -1L
        } else 0L
        val sig = "$icon|$frac|$path|$stamp"
        if (sig == iconSig) return iconBmp
        iconSig = sig
        // sig 变化（换图标 / 拖大小滑杆 / 文件更新）会丢弃旧图；不 recycle 的话
        // 拖一次滑杆生成几十张 64×64 位图，低内存机型会抖动。替换前先回收旧的。
        iconBmp?.let { if (!it.isRecycled) it.recycle() }
        iconBmp = null
        val bmp = if (icon == "custom" && stamp == -1L) null
        else runCatching { renderIcon(icon, path, frac) }.getOrNull()
        if (bmp == null) {
            iconFailures++
            if (iconFailures >= ICON_FAIL_LIMIT) {
                iconFallback = true
                com.preciseclock.lh.CrashReporter.note(this, "island/icon-fallback",
                    IllegalStateException("icon render failed $iconFailures times, fall back to resource"))
            }
        } else {
            iconFailures = 0
            iconBmp = bmp
        }
        return iconBmp
    }

    /** 把图标本体画进 PIC_CANVAS × PIC_CANVAS 的透明正方形，占 side 见方、居中。 */
    private fun renderIcon(icon: String, path: String, frac: Float): android.graphics.Bitmap? {
        val canvasSize = PIC_CANVAS
        val side = (canvasSize * frac).toInt().coerceAtLeast(8)
        val off = (canvasSize - side) / 2f
        val out = androidx.core.graphics.createBitmap(
            canvasSize, canvasSize, android.graphics.Bitmap.Config.ARGB_8888
        )
        val c = android.graphics.Canvas(out)
        if (icon == "custom") {
            val src = runCatching { decodeIconFile(path, PIC_CANVAS) }.getOrNull() ?: return null
            try {
                // 自定义图同样按墨迹裁边：用户传的图若自带透明留白，裁掉后图标也能显得更大；
                // 全是实心像素的图（照片类）墨迹就是整张图，等于不裁
                val ink = inkBounds(src) ?: return null
                // 按墨迹的宽高比塞进 side 见方，多出来的方向两侧留透明，不拉伸
                val scale = minOf(side.toFloat() / ink.width(), side.toFloat() / ink.height())
                val w = ink.width() * scale
                val h = ink.height() * scale
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    isFilterBitmap = true
                }
                c.drawBitmap(
                    src, ink,
                    android.graphics.RectF(
                        off + (side - w) / 2f, off + (side - h) / 2f,
                        off + (side + w) / 2f, off + (side + h) / 2f
                    ),
                    paint
                )
            } finally {
                // 解码出来的源图只在这一轮绘制用，用完立刻回收，别留在缓存外的堆里
                src.recycle()
            }
        } else {
            val d = androidx.core.content.ContextCompat.getDrawable(this, islandIconRes())
                ?.mutate() ?: return null
            // 内置矢量图标自己带一圈内建留白（例如时钟是 group 缩到 78%、图形又只占 24 格里的 20 格），
            // 直接按 bounds 画，实际图形只占槽位 6 成多。所以先整块画出来，再按「真实墨迹」裁边，
            // 把图形本身铺到目标尺寸——这部分才是能让岛上图标真正变大的空间。
            val tmp = androidx.core.graphics.createBitmap(
                canvasSize, canvasSize, android.graphics.Bitmap.Config.ARGB_8888
            )
            val tmpCanvas = android.graphics.Canvas(tmp)
            d.setBounds(0, 0, canvasSize, canvasSize)
            // 岛上图标统一白色，和系统岛其它图标一致
            d.setTint(android.graphics.Color.WHITE)
            d.draw(tmpCanvas)
            try {
                val ink = inkBounds(tmp) ?: return null
                // 按墨迹保持比例放进 side 见方并居中，避免非正方形图形被拉变形
                val scale = minOf(side.toFloat() / ink.width(), side.toFloat() / ink.height())
                val w = ink.width() * scale
                val h = ink.height() * scale
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    isFilterBitmap = true
                }
                c.drawBitmap(
                    tmp, ink,
                    android.graphics.RectF(
                        off + (side - w) / 2f, off + (side - h) / 2f,
                        off + (side + w) / 2f, off + (side + h) / 2f
                    ),
                    paint
                )
            } finally {
                tmp.recycle()
            }
        }
        return out
    }

    /**
     * 按最大边降采样解码：用户选的图可能是几千万像素的相机照片，
     * 直接 decodeFile + 逐像素扫描会瞬间吃掉几十 MB，这里先只读尺寸再按 2 的幂降采样。
     */
    private fun decodeIconFile(path: String, maxSide: Int): android.graphics.Bitmap? {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxSide ||
            bounds.outHeight / (sample * 2) >= maxSide
        ) {
            sample *= 2
        }
        return android.graphics.BitmapFactory.decodeFile(
            path,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        )?.takeIf { it.width > 0 && it.height > 0 }
    }

    /** 位图里非透明像素的外接矩形；整张全透明时返回 null。 */
    private fun inkBounds(bmp: android.graphics.Bitmap): android.graphics.Rect? {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        var left = w
        var top = h
        var right = -1
        var bottom = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if (px[row + x] ushr 24 != 0) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        if (right < left || bottom < top) return null
        return android.graphics.Rect(left, top, right + 1, bottom + 1)
    }

    /**
     * 最简前台通知：不读任何设置、不解码任何图片。
     * 只为了让 onCreate 第一毫秒就满足「必须尽快 startForeground」，
     * 真正的岛内容由紧随其后的 [build] 覆写。
     */
    private fun minimal(): Notification {
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("")
            .setContentText("")
            .setSmallIcon(R.drawable.ic_island_clock)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setCategory(Notification.CATEGORY_STATUS)
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    // ---------- 通知组装 ----------

    /** 文本由 push() 算好后传入，保证 signature 与实际推送内容完全一致。 */
    private fun build(text: String, label: String): Notification {
        // 左右两个独立文本位，绝不拼接：
        //   左侧 contentTitle / android.title    = 事件名 或 自定义左文字 或 时间源名
        //   右侧 shortCriticalText / contentText = 倒计时 或 时间
        val contentText = text
        val hyperMode = prefs.islandMode == "hyperisland"

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(label)
            .setContentText(contentText)
            .setSmallIcon(smallIcon())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(contentIntent())
            .setVisibility(Notification.VISIBILITY_PUBLIC)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // status 分类 + 前台服务立即行为，配合下面的 promoted extras 进状态栏胶囊。
            builder.setCategory(Notification.CATEGORY_STATUS)
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        // 关闭按钮：部分实现会把 action 显示成岛上的按钮。
        // 图标不能传 null——个别 ROM 在打包 Action 时会直接 NPE，这里统一用内置矢量。
        builder.addAction(
            Notification.Action.Builder(
                Icon.createWithResource(this, R.drawable.ic_island_flag),
                ui().getString(R.string.common_close),
                stopIntent()
            ).build()
        )

        val notif = builder.build()
        // 原生模式：发 requestPromotedOngoing，让 SystemUI 收进胶囊；
        // HyperIsland 模式：不发，避免同时渲染 MIUI 原生胶囊，只留 HyperIsland 自己的岛。
        if (!hyperMode) {
            notif.extras.putBoolean("android.requestPromotedOngoing", true)
        }
        // 右侧主时间位只放倒计时；事件名放 title 位，两者分开不拼接。
        notif.extras.putCharSequence("android.shortCriticalText", text)
        notif.extras.putCharSequence("android.title", label)
        notif.extras.putCharSequence("android.text", contentText)
        notif.extras.putString("preciseclock.island_mode", if (hyperMode) "hyperisland" else "native")
        return notif
    }

    // minSdk 26，通知通道恒可用，这里不再做 SDK 判断。
    // 通道在 onCreate 里建、早于设置初始化，所以这里只用系统语言，不走 LocaleHelper。
    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_island_name),
            // 焦点通知/超级岛只接管高重要性的通知通道
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.channel_island_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(ch)
    }

    override fun onDestroy() {
        alive = false
        RuntimeState.islandServiceAlive = false
        RuntimeState.islandVisible = false
        instanceRef = null
        iconBmp?.let { if (!it.isRecycled) it.recycle() }
        iconBmp = null
        stopTicker()
        updateThread?.quitSafely()
        updateThread = null
        updateHandler = null
        scope?.cancel()
        scope = null
        runCatching {
            getSystemService(NotificationManager::class.java).cancel(NOTIFY_ID)
        }
        super.onDestroy()
    }
}
