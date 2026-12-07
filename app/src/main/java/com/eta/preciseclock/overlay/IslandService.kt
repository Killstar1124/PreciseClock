package com.eta.preciseclock.overlay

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
import com.eta.preciseclock.MainActivity
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Events
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.time.Clock
import com.eta.preciseclock.time.Sources
import com.eta.preciseclock.time.TimeFmt
import com.eta.preciseclock.time.labelText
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
        const val ACTION_START = "com.eta.preciseclock.island.START"
        const val ACTION_STOP = "com.eta.preciseclock.island.STOP"
        private const val CHANNEL_ID = "clock_island"
        private const val NOTIFY_ID = 1002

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

        fun start(ctx: Context) {
            val i = Intent(ctx, IslandService::class.java).setAction(ACTION_START)
            ctx.startForegroundService(i)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, IslandService::class.java))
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
            uiCtx = com.eta.preciseclock.LocaleHelper.wrap(this, lang)
            uiLang = lang
        }
        return uiCtx!!
    }

    private val handler = Handler(Looper.getMainLooper())
    private var ticker: Runnable? = null
    private var scope: CoroutineScope? = null
    private var lastSub = ""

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
        // 顺序很关键：系统只给 startForegroundService 之后很短的时间窗口，
        // 逾时会异步抛 ForegroundServiceDidNotStartInTimeException 直接崩掉进程。
        // 所以这里先用「不依赖任何设置」的通道和最简通知把前台身份立起来，
        // 再去读设置、拼真正的岛内容。
        createChannel()
        foregroundStarted = runCatching { startForeground(NOTIFY_ID, minimal()) }
            .onFailure { com.eta.preciseclock.CrashReporter.note(this, "island/startForeground", it) }
            .isSuccess
        prefs = Prefs.get(this)
        Clock.applyPrefs(prefs)
        // 前台身份已立，再推一次真实内容（图标、标题、副行都按设置来）
        runCatching { push() }
            .onFailure { com.eta.preciseclock.CrashReporter.note(this, "island/firstPush", it) }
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
            // 没挂上前台通知就直接 stopSelf 会被系统当成「起了服务却没 startForeground」而崩进程
            if (foregroundStarted) stopSelf()
            return START_NOT_STICKY
        }
        // 兜底：onCreate 里的 startForeground 万一抛过，这里必须补上。
        // 补不上也不能 stopSelf —— 那正是 ForegroundServiceDidNotStartInTimeException 的来源。
        if (!foregroundStarted) {
            foregroundStarted = runCatching { startForeground(NOTIFY_ID, minimal()) }
                .onFailure { com.eta.preciseclock.CrashReporter.note(this, "island/startForeground-retry", it) }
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
        val r = object : Runnable {
            override fun run() {
                // 一秒一跳的循环里任何异常都不能漏出去：这里抛出去就是整个进程崩溃。
                runCatching { push() }
                    .onFailure { com.eta.preciseclock.CrashReporter.note(this@IslandService, "island/tick", it) }
                handler.postDelayed(this, 1000L)
            }
        }
        ticker = r
        // 先对齐到下一个整秒再跳，避免每次启动都偏着几百毫秒走，秒数刷新节奏稳定
        val now = System.currentTimeMillis()
        val first = 1000L - now % 1000L
        handler.postDelayed(r, first)
    }

    private fun stopTicker() {
        ticker?.let { handler.removeCallbacks(it) }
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
        return TimeFmt.format(Clock.now, pattern)
    }

    /** 去掉 SimpleDateFormat 格式串里的毫秒段（SSS / SS / S 及其前面的点） */
    private fun stripMillis(pattern: String): String =
        pattern.replace(Regex("[.:]?S+"), "").trim()

    /** 当前展示的倒计时事件；过期后自动失效，回落到当前时间。 */
    private fun activeEvent() = Events.active(Clock.now)

    /** 岛左侧：有倒计时事件时显示事件名，否则用自定义通知文字；没开自定义就是空的 */
    private fun islandLeft(): String {
        activeEvent()?.let { return it.title.ifBlank { ui().getString(R.string.event_default_title) } }
        val raw = if (prefs.islandContentOn) prefs.islandLeftText.trim() else ""
        // 岛上宽度由系统排版决定，左侧文字过长会把右侧时间挤成半截，
        // 所以这里先自己收一收：超过 12 字截断加省略号，保证时间始终完整。
        return if (raw.length > ISLAND_LEFT_MAX) raw.take(ISLAND_LEFT_MAX) + "…" else raw
    }

    /**
     * 岛右侧：时间。
     * - 有倒计时事件 → 直接显示剩余时长；
     * - 开了「自定义通知内容」→ 按右侧的时间格式串输出，留空显示跟随主格式
     * - 关着 → 默认 HH:mm:ss
     */
    private fun islandText(): String {
        activeEvent()?.let { return Events.countdownText(it.targetMillis, Clock.now) }
        if (!prefs.islandContentOn) return islandTime()
        // 右侧格式留空 = 跟随设置里的「时间格式」，不再分两套逻辑
        val pattern = stripMillis(prefs.islandRightPattern)
        if (pattern.isBlank()) return islandTime()
        return TimeFmt.format(Clock.now, pattern)
    }

    /** 文本没变就不推：岛上每次更新都要过 SystemUI 的通知管线，白推只会让动画排队。 */
    private fun push() {
        // 不再按「在不在本应用内」收岛：前台服务必须一直挂着通知，
        // 收起来还得再拉一次服务，正是那条会把进程崩掉的路径。岛常显即可。
        val text = islandText()
        // 变化判定要把左侧文字一起算进去，否则改左侧文字岛不刷新
        val signature = islandLeft() + "|" + subtitle() + "|" + text
        if (signature == lastSub) return
        lastSub = signature
        runCatching {
            getSystemService(NotificationManager::class.java).notify(NOTIFY_ID, build())
        }.onFailure { com.eta.preciseclock.CrashReporter.note(this, "island/notify", it) }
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
        val bmp = if (icon == "custom" && stamp == -1L) null
        else runCatching { renderIcon(icon, path, frac) }.getOrNull()
        if (bmp == null) {
            iconFailures++
            if (iconFailures >= ICON_FAIL_LIMIT) {
                iconFallback = true
                com.eta.preciseclock.CrashReporter.note(this, "island/icon-fallback",
                    IllegalStateException("icon render failed $iconFailures times, fall back to resource"))
            }
            iconBmp = null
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

    private fun build(): Notification {
        val text = islandText()
        // 倒计时进行时副行只留事件名，收起时间源与 RTT 后缀。
        val sub = if (activeEvent() != null) "" else subtitle()
        val contentText = when {
            islandLeft().isBlank() -> sub
            sub.isBlank() -> islandLeft()
            else -> "${islandLeft()} · $sub"
        }

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(text)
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
        // 推广常驻通知：让 SystemUI 把这条常驻通知收进状态栏胶囊（对照 Live Clock 的 extras）。
        notif.extras.putBoolean("android.requestPromotedOngoing", true)
        notif.extras.putCharSequence("android.shortCriticalText", text)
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
        stopTicker()
        scope?.cancel()
        scope = null
        runCatching {
            getSystemService(NotificationManager::class.java).cancel(NOTIFY_ID)
        }
        super.onDestroy()
    }
}
