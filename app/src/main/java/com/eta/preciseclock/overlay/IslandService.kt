package com.eta.preciseclock.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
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
import io.github.d4viddf.hyperisland_kit.HyperIslandNotification
import io.github.d4viddf.hyperisland_kit.HyperPicture
import io.github.d4viddf.hyperisland_kit.models.ImageTextInfoLeft
import io.github.d4viddf.hyperisland_kit.models.ImageTextInfoRight
import io.github.d4viddf.hyperisland_kit.models.PicInfo
import io.github.d4viddf.hyperisland_kit.models.TextInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 超级岛（Island）模式。
 *
 * 两条路径：
 *
 * 1. **原生上岛**（设备支持时默认走这条）
 *    直接按官方「客户端接入」的方式构建通知：`notification.extras["miui.focus.param"]`
 *    里塞 param_v2 + param_island（大岛 / 小岛区域），由 SystemUI 自己渲染。
 *    好处是没有中间人：HyperIsland 那类模块看到通知已经带 focus 参数就会跳过
 *    （`NotificationHook` 里 `if (extras.containsKey("miui.focus.param") && !forceRefresh) return`），
 *    不会再把通知重新代发一遍，也就没有「代理转发 → 重新排版 → 动画排队」这段延迟。
 *
 * 2. **兼容路径**（不是小米设备 / 没有焦点通知权限 / 没有岛特性）
 *    退回普通常驻通知，交给 HyperIsland 之类的模块自行接管。
 *
 * 刷新策略：每秒检查一次，但**只有格式化后的文本真的变了才 notify**。
 * 超级岛每次更新都要过 SystemUI 的焦点通知管线，重复推同样的内容只会让动画排队、看起来更卡。
 */
class IslandService : Service() {

    companion object {
        const val ACTION_START = "com.eta.preciseclock.island.START"
        const val ACTION_STOP = "com.eta.preciseclock.island.STOP"
        private const val CHANNEL_ID = "clock_island"
        private const val NOTIFY_ID = 1002
        private const val PIC_KEY = "clock"

        fun start(ctx: Context) {
            val i = Intent(ctx, IslandService::class.java).setAction(ACTION_START)
            ctx.startForegroundService(i)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, IslandService::class.java))
        }

        /** 设备是否支持原生焦点通知/超级岛（小米设备 + 焦点通知权限 + 岛特性位）。 */
        fun nativeSupported(ctx: Context): Boolean = runCatching {
            HyperIslandNotification.isSupported(ctx)
        }.getOrDefault(false)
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
    private var nativeIsland = false
    private var lastSub = ""
    // 自定义岛图标按「路径 + 文件修改时间/长度」缓存：push 的变化签名含每秒都在变的时间文本，
    // 不缓存就会每秒在主线程 decodeFile 一次。仅记路径时，换图若覆盖同一路径会复用旧位图，
    // 因此文件变了（lastModified/长度变化）必须重新解码。
    private var iconBmpPath: String? = null
    private var iconBmpKey: Long = 0L
    private var iconBmp: android.graphics.Bitmap? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs.get(this)
        Clock.applyPrefs(prefs)
        nativeIsland = prefs.nativeIsland && nativeSupported(this)
        createChannel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            s.launch {
                prefs.revision.collect {
                    Clock.applyPrefs(prefs)
                    nativeIsland = prefs.nativeIsland && nativeSupported(this@IslandService)
                    // 兜底自检：总开关或岛开关已关，就自己收掉，避免关闭链路漏停导致岛残留
                    if (!prefs.overlayOn || !prefs.islandOn) {
                        stopSelf()
                        return@collect
                    }
                    // 设置改了（格式/时间源/是否显示延迟）要强制重推一次
                    lastSub = ""
                    push()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        lastSub = ""
        startForeground(NOTIFY_ID, build())
        startTicker()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startTicker() {
        stopTicker()
        val r = object : Runnable {
            override fun run() {
                push()
                handler.postDelayed(this, 1000L)
            }
        }
        ticker = r
        handler.post(r)
    }

    private fun stopTicker() {
        ticker?.let { handler.removeCallbacks(it) }
        ticker = null
    }

    /**
     * 岛上跟随「时间格式」设置，但要把毫秒那段去掉。
     *
     * 岛每次更新都要走 SystemUI 的焦点通知管线（百毫秒级、还会排队），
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
        return if (prefs.islandContentOn) prefs.islandLeftText.trim() else ""
    }

    /**
     * 岛右侧：时间。
     * - 有倒计时事件 → 直接显示剩余时长；
     * - 开了「自定义通知内容」→ 按右侧的时间格式串输出，留空显示 Live Clock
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

    /** 岛上用的图标：内置三种，或用户自己选的图片（读不到就退回时钟） */
    private fun islandPicture(): HyperPicture {
        val key = PIC_KEY
        return when (prefs.islandIcon) {
            "calendar" -> HyperPicture(key, this, R.drawable.ic_island_calendar)
            "globe" -> HyperPicture(key, this, R.drawable.ic_island_globe)
            "alarm" -> HyperPicture(key, this, R.drawable.ic_island_alarm)
            "timer" -> HyperPicture(key, this, R.drawable.ic_island_timer)
            "hourglass" -> HyperPicture(key, this, R.drawable.ic_island_hourglass)
            "flag" -> HyperPicture(key, this, R.drawable.ic_island_flag)
            "custom" -> {
                val bmp = customIconBitmap(prefs.islandIconPath)
                if (bmp != null) HyperPicture(key, bmp)
                else HyperPicture(key, this, R.drawable.ic_island_clock)
            }
            "clock" -> HyperPicture(key, this, R.drawable.ic_island_clock)
            else -> HyperPicture(key, this, R.drawable.ic_island_clock)
        }
    }

    /** 自定义图标按路径+文件指纹缓存：路径或文件内容变了才重新解码。 */
    private fun customIconBitmap(path: String): android.graphics.Bitmap? {
        if (path.isBlank()) return null
        val f = java.io.File(path)
        // 文件不在 / 长度为 0 时 key 记为 -1（与任何真实指纹都不同）：
        // 以前统一记 0，路径也没变，之后用户把图补回来这里会一直沿用「失败」的缓存，
        // 岛就永远是回落的时钟图标，只能重启应用才恢复。
        val key = if (f.isFile && f.length() > 0L) f.lastModified() * 31L + f.length() else -1L
        if (path != iconBmpPath || key != iconBmpKey) {
            iconBmpPath = path
            iconBmpKey = key
            iconBmp = if (key == -1L) null
            else runCatching { android.graphics.BitmapFactory.decodeFile(path) }.getOrNull()
        }
        return iconBmp
    }

    /** 文本没变就不推：岛上每次更新都要过 SystemUI 的焦点通知管线，白推只会让动画排队。 */
    private fun push() {
        // 在本应用里就不上岛，别挡自己的界面（回到桌面才显示）
        if (AppGate.visible) return
        val text = islandText()
        // 变化判定要把左侧文字一起算进去，否则改左侧文字岛不刷新
        val signature = islandLeft() + "|" + subtitle() + "|" + text
        if (signature == lastSub) return
        lastSub = signature
        runCatching {
            getSystemService(NotificationManager::class.java).notify(NOTIFY_ID, build())
        }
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

    private fun build(): Notification {
        val now = Clock.now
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
            .setSmallIcon(R.drawable.ic_stat_clock)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(now)
            .setUsesChronometer(true)
            .setChronometerCountDown(false)
            .setContentIntent(contentIntent())
            .setVisibility(Notification.VISIBILITY_PUBLIC)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // CATEGORY_STOPWATCH 是 API 31 才有的分类，26–30 不设也不影响显示（只是少了「秒表」归类）。
            builder.setCategory(Notification.CATEGORY_STOPWATCH)
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        // 关闭按钮：部分实现会把 action 显示成岛上的按钮
        builder.addAction(Notification.Action.Builder(null, ui().getString(R.string.common_close), stopIntent()).build())

        val notif = builder.build()
        if (nativeIsland) {
            runCatching { injectFocusParam(notif, islandLeft(), text) }
        }
        return notif
    }

    /**
     * 按官方客户端接入写入 miui.focus.param：
     *
     * - bigIslandArea：摘要态大岛，左侧图标 + 时间文本
     * - smallIslandArea：胶囊态只留图标
     * - iconTextInfo：展开态（焦点通知卡片）的主标题
     * - updatable = true（kit 默认）：允许同一 notifyId 持续刷新，时钟必须开
     * - isShowNotification = false：只上岛，通知栏那条由前台服务通知自己负责
     */
    private fun injectFocusParam(notif: Notification, leftText: String, text: String) {
        val island = HyperIslandNotification
            .Builder(this, "precise_clock", text)
            .addPicture(islandPicture())
            .setEnableFloat(false)
            .setIslandFirstFloat(false)
            .setShowNotification(false)
            .setIslandConfig(
                priority = 1,
                timeout = 86_400,
                dismissible = false,
                needCloseAnimation = false
            )
            .setIconTextInfo(PIC_KEY, text)
            // 左图标、右时间：胶囊左右都有内容才对称；只往左边堆文字会右半边空一大块。
            .setBigIslandInfo(
                left = ImageTextInfoLeft(
                    type = 1,
                    picInfo = PicInfo(type = 1, pic = PIC_KEY),
                    // 左侧文字为空时只放图标，岛屿排版会自动收紧
                    textInfo = if (leftText.isBlank()) null
                        else TextInfo(title = leftText)
                ),
                right = ImageTextInfoRight(
                    type = 2,
                    textInfo = TextInfo(title = text)
                )
            )
            .setSmallIsland(PIC_KEY)

        val extras = Bundle()
        extras.putString("miui.focus.param", island.buildJsonParam())
        extras.putAll(island.buildResourceBundle())
        notif.extras.putAll(extras)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                CHANNEL_ID,
                ui().getString(R.string.channel_island_name),
                // 焦点通知/超级岛只接管高重要性的通知通道
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = ui().getString(R.string.channel_island_desc)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    override fun onDestroy() {
        stopTicker()
        scope?.cancel()
        scope = null
        runCatching {
            getSystemService(NotificationManager::class.java).cancel(NOTIFY_ID)
        }
        super.onDestroy()
    }
}
