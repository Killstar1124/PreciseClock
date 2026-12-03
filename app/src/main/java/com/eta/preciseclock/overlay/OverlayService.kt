package com.eta.preciseclock.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.eta.preciseclock.MainActivity
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Events
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.time.Clock
import com.eta.preciseclock.time.Sources
import com.eta.preciseclock.time.TimeFmt
import com.eta.preciseclock.time.labelText
import com.eta.preciseclock.ui.clockAndroidTypeface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 悬浮时钟：前台服务 + WindowManager 直接添加原生 View（比 ComposeView 稳，不依赖 LifecycleOwner）。
 */
class OverlayService : Service() {

    companion object {
        const val ACTION_SHOW = "com.eta.preciseclock.action.SHOW"
        const val ACTION_HIDE = "com.eta.preciseclock.action.HIDE"
        private const val CHANNEL_ID = "overlay_clock"
        private const val NOTIFY_ID = 1001

        /** 当前存活的服务实例，供控制器在关闭时立即摘视图，不依赖 stopService 的时序 */
        @Volatile
        private var instance: OverlayService? = null

        /** 关闭开关时立即把已挂上的悬浮窗视图摘掉（视图不存在则空操作） */
        fun detachNow() {
            instance?.detachViews()
        }

        fun start(ctx: Context) {
            val intent = Intent(ctx, OverlayService::class.java).setAction(ACTION_SHOW)
            ctx.startForegroundService(intent)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, OverlayService::class.java))
        }
    }

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs

    private var root: LinearLayout? = null
    private var dotView: DotClockView? = null
    private var timeText: TextView? = null
    private var subText: TextView? = null
    private var closeBtn: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    /** 透明穿透样式专用：胶囊本身点不中，所以单独挂一个可点的 ✕ 小窗 */
    private var closeHandle: TextView? = null
    private var closeParams: WindowManager.LayoutParams? = null
    /** closeHandle 是否已经挂到 WindowManager 上。
     *  不能用 isAttachedToWindow 判断：刚 addView 的那一帧 attach 回调还没跑完，
     *  标志仍为 false，会被误判成没挂载而重复 addView，抛 already-added。 */
    private var closeAdded = false

    private val handler = Handler(Looper.getMainLooper())
    private var ticker: Runnable? = null
    private var scope: CoroutineScope? = null

    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0
    private var dragged = false

    override fun onCreate() {
        super.onCreate()
        instance = this
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = Prefs.get(this)
        createChannel()
        Clock.applyPrefs(prefs)

        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            var firstCollect = true
            s.launch {
                prefs.revision.collect {
                    Clock.applyPrefs(prefs)
                    // 兜底自检：总开关或悬浮窗子开关已关，就自己收掉，避免关闭链路漏停
                    if (!prefs.overlayOn || !prefs.overlayWindow) {
                        detachViews()
                        stopSelf()
                        return@collect
                    }
                    // 首帧由 onStartCommand → showOverlay 建窗并套样式，这里不再重复一遍，
                    // 否则 closeHandle 会被初始化两次，叠加挂载时序竞态
                    if (firstCollect) {
                        firstCollect = false
                        return@collect
                    }
                    applyStyle()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE) {
            closeAll()
            return START_NOT_STICKY
        }
        startForeground(NOTIFY_ID, buildNotification())
        if (root == null) {
            showOverlay()
        } else {
            applyStyle()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * 整体退出（方案甲）：关掉总开关，悬浮窗与超级岛一起收，和首页总开关关闭行为一致。
     * 之前悬浮窗上的 ✕ 只停自己、漏停岛，导致岛在后台继续跑。
     */
    private fun closeAll() {
        detachViews()
        OverlayController.hide(this)
    }

    /**
     * 彻底摘掉所有悬浮窗视图：主胶囊容器 + 透明穿透样式专用的独立 ✕ 小窗。
     * 关闭路径先主动摘一遍，不依赖 onDestroy 的时序，避免服务停止竞态下窗口残留。
     *
     * 注意：这里不能用 isAttachedToWindow 做守卫——视图刚 addView 尚未走完 attach
     * 回调、或正在 detach 的瞬间，该标志可能为 false；一旦跳过 removeView 却把字段
     * 置空，旧窗口就会残留且引用丢失，反复开关后越积越多。无条件 removeView，异常吞掉即可。
     */
    private fun detachViews() {
        root?.let { v -> runCatching { wm.removeView(v) } }
        closeHandle?.let { v ->
            v.visibility = View.INVISIBLE
            runCatching { wm.removeView(v) }
        }
        root = null
        closeHandle = null
        closeParams = null
        closeAdded = false
        closeBtn = null
        timeText = null
        subText = null
        dotView = null
    }

    // ---------------- 悬浮窗 ----------------

    private fun windowFlags(): Int {
        var f = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        // 「透明穿透」样式：锁定时所有点击直接落到底下的抢购 App，这行字只是看时间；
        // 未锁定（可拖动）时放开触摸，方便直接挪动悬浮窗
        if (prefs.overlayStyle == "pill" && prefs.lockPosition) {
            f = f or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        if (prefs.keepScreenOn) {
            f = f or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        }
        return f
    }

    private fun initialParams(): WindowManager.LayoutParams {
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            windowFlags(),
            PixelFormat.TRANSLUCENT
        )
        p.gravity = Gravity.TOP or Gravity.START
        p.x = if (prefs.rememberPosition && prefs.posX >= 0) prefs.posX else 40
        p.y = if (prefs.rememberPosition && prefs.posY >= 0) prefs.posY else 300
        return p
    }

    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            prefs.overlayOn = false
            stopSelf()
            return
        }
        // 重建前先清一遍：避免上一轮残留的窗口视图没摘干净，重复 addView 后叠加累积
        detachViews()

        val dp = resources.displayMetrics.density

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val mainText = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setTextColor(Color.WHITE)
            setShadowLayer(1.5f, 0f, 0f, Color.argb(120, 0, 0, 0))
            includeFontPadding = false
        }
        val sub = TextView(this).apply {
            setTextColor(Color.argb(200, 255, 255, 255))
            includeFontPadding = false
        }
        column.addView(mainText)
        column.addView(sub)

        val close = TextView(this).apply {
            text = "✕"
            setTextColor(Color.argb(150, 255, 255, 255))
            setPadding((10 * dp).toInt(), 0, (2 * dp).toInt(), 0)
        }
        close.setOnClickListener {
            closeAll()
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * dp).toInt(), (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
        }
        val dot = DotClockView(this).apply {
            visibility = android.view.View.GONE
        }
        dotView = dot

        container.addView(column)
        container.addView(dot)
        container.addView(close)
        container.setOnTouchListener { _, ev -> onTouch(ev) }

        timeText = mainText
        subText = sub
        closeBtn = close
        root = container

        val p = initialParams()
        params = p
        try {
            wm.addView(container, p)
        } catch (e: Exception) {
            prefs.overlayOn = false
            stopSelf()
            return
        }

        applyStyle()
        startTicker()
    }

    private fun applyStyle() {
        val container = root ?: return
        val p = params ?: return
        val dp = resources.displayMetrics.density
        val style = prefs.overlayStyle

        when (style) {
            "pill" -> {
                // 透明穿透胶囊：没有实心底，只有一圈极淡描边，点击穿透到下层应用
                // 右侧多留一点空间给 ✕，别让时间压到它身上
                val padEnd = (10 * dp).toInt() + if (prefs.showCloseButton) (26 * dp).toInt() else 0
                container.setPadding((10 * dp).toInt(), (6 * dp).toInt(), padEnd, (6 * dp).toInt())
                container.background = GradientDrawable().apply {
                    cornerRadius = 22 * dp
                    setColor(prefs.bgColor)
                    setStroke(
                        (1 * dp).toInt(),
                        if (!prefs.lockPosition) Color.argb(200, 255, 190, 60)
                        else Color.argb(46, 255, 255, 255)
                    )
                }
                timeText?.visibility = android.view.View.VISIBLE
                dotView?.visibility = android.view.View.GONE
                closeBtn?.visibility = android.view.View.GONE
            }
            "dot" -> {
                container.setPadding(
                    (14 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt(), (8 * dp).toInt()
                )
                container.background = GradientDrawable().apply {
                    cornerRadius = 18 * dp
                    setColor(prefs.bgColor)
                    setStroke(
                        (1 * dp).toInt(),
                        if (!prefs.lockPosition) Color.argb(200, 255, 190, 60)
                        else Color.argb(40, 255, 255, 255)
                    )
                }
                timeText?.visibility = android.view.View.GONE
                dotView?.apply {
                    visibility = android.view.View.VISIBLE
                    dotColor = prefs.textColor
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        (prefs.fontSize * 3.2f * dp).toInt()
                    )
                }
                closeBtn?.visibility = if (prefs.showCloseButton) android.view.View.VISIBLE else android.view.View.GONE
            }
            else -> {
                // 磨砂玻璃卡片：20dp 大圆角，顶部轻微提亮做出玻璃高光，细白描边收边。
                container.setPadding(
                    (14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt()
                )
                container.background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(lighten(prefs.bgColor, 0.14f), prefs.bgColor)
                ).apply {
                    cornerRadius = 20 * dp
                    setStroke(
                        (1 * dp).toInt(),
                        if (!prefs.lockPosition) Color.argb(200, 255, 190, 60)
                        else Color.argb(28, 255, 255, 255)
                    )
                }
                timeText?.visibility = android.view.View.VISIBLE
                dotView?.visibility = android.view.View.GONE
                closeBtn?.visibility = if (prefs.showCloseButton) android.view.View.VISIBLE else android.view.View.GONE
            }
        }

        timeText?.apply {
            textSize = prefs.fontSize.toFloat()
            typeface = if (prefs.overlayStyle == "pill") Typeface.MONOSPACE
            else clockAndroidTypeface(prefs.clockFont, prefs.clockWeight, prefs, this@OverlayService)
            setTextColor(prefs.textColor)
        }
        subText?.apply {
            textSize = (prefs.fontSize * 0.45f).coerceAtLeast(9f)
            setTextColor(withAlpha(prefs.textColor, 0.75f))
            visibility = if (style != "dot" && (prefs.showSourceName || prefs.showRtt))
                android.view.View.VISIBLE else android.view.View.GONE
        }

        // 透明穿透样式的窗口整体 FLAG_NOT_TOUCHABLE，胶囊里的 ✕ 永远收不到点击，
        // 所以另挂一个小圆点窗口专门负责「关掉悬浮窗」。
        syncCloseHandle(style)

        p.flags = windowFlags()
        try {
            wm.updateViewLayout(container, p)
        } catch (_: Exception) {
        }

        updateContent()
    }

    private fun withAlpha(color: Int, ratio: Float): Int {
        val a = (Color.alpha(color) * ratio).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    /** 朝白色提亮一点，用于玻璃卡片顶部高光；保留原透明度。 */
    private fun lighten(color: Int, ratio: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * ratio).toInt()
        val g = (Color.green(color) + (255 - Color.green(color)) * ratio).toInt()
        val b = (Color.blue(color) + (255 - Color.blue(color)) * ratio).toInt()
        return Color.argb(Color.alpha(color), r, g, b)
    }

    /**
     * 「透明穿透」样式的关闭按钮。
     *
     * 该样式整个窗口都是 FLAG_NOT_TOUCHABLE（点击必须落到底下的抢购 App），
     * 所以胶囊里的 ✕ 收不到触摸。这里另挂一个极小的透明窗口，
     * 位置正好压在胶囊内部右侧 ✕ 的那块区域上，看上去就是胶囊里的一个 ✕。
     */
    private fun syncCloseHandle(style: String) {
        val need = style == "pill" && prefs.showCloseButton
        if (!need) {
            closeHandle?.let {
                runCatching { wm.removeView(it) }
            }
            closeHandle = null
            closeParams = null
            closeAdded = false
            return
        }
        val dp = resources.displayMetrics.density
        val size = (30 * dp).toInt()
        if (closeHandle == null) {
            closeHandle = TextView(this).apply {
                text = "✕"
                setTextColor(Color.argb(160, 255, 255, 255))
                textSize = 12f
                gravity = Gravity.CENTER
                includeFontPadding = false
                // 先隐藏：等胶囊测量完、坐标对准到胶囊右侧后再显示，
                // 避免小窗先挂在默认左上角 (0,0) 闪一下再跳过去
                visibility = View.INVISIBLE
                // 不画底、不描边：看起来就是胶囊里原有的那个 ✕
                setOnClickListener {
                    closeAll()
                }
            }
        }
        val view = closeHandle ?: return
        val p = closeParams ?: WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }.also { closeParams = it }
        p.width = size
        p.height = size
        placeCloseHandle()
        if (closeAdded) {
            try {
                wm.updateViewLayout(view, p)
            } catch (_: Exception) {
            }
        } else {
            try {
                wm.addView(view, p)
                closeAdded = true
            } catch (e: Exception) {
                // 走到这里多是「already been added」：上一次 addView 其实已成功，
                // 只是挂载标志还没就绪又进来一次。此时视图仍在窗口上，绝不能把引用清空，
                // 否则就成了摘不掉的残留 ✕；按已挂载对齐布局即可。
                val alreadyAdded = e.message?.contains("already", ignoreCase = true) == true
                if (alreadyAdded) {
                    closeAdded = true
                    runCatching { wm.updateViewLayout(view, p) }
                } else {
                    closeHandle = null
                    closeParams = null
                    closeAdded = false
                    return
                }
            }
            // 刚加上去时主胶囊可能还没测量完，等一帧再对准
            root?.post { placeCloseHandle() }
        }
    }

    /** 把 ✕ 摆到胶囊内部右侧、垂直居中（胶囊右下角留出的那块空白） */
    private fun placeCloseHandle() {
        val cp = closeParams ?: return
        val main = params ?: return
        val w = root?.width ?: 0
        val h = root?.height ?: 0
        if (w <= 0 || h <= 0) return
        val dp = resources.displayMetrics.density
        cp.x = main.x + w - cp.width - (6 * dp).toInt()
        cp.y = main.y + (h - cp.height) / 2
        closeHandle?.let {
            it.visibility = View.VISIBLE
            try {
                wm.updateViewLayout(it, cp)
            } catch (_: Exception) {
            }
        }
    }

    private fun updateContent() {
        val activeEvent = Events.active(Clock.now)
        val mainText = if (activeEvent != null) {
            Events.countdownText(activeEvent.targetMillis, Clock.now)
        } else {
            TimeFmt.format(Clock.now, prefs.format)
        }
        timeText?.text = mainText
        dotView?.text = mainText

        val subTextLine = if (activeEvent != null) {
            // 倒计时进行时副行只留事件名，收起时间源与 RTT；标题留空用默认名兜底。
            activeEvent.title.ifBlank { getString(R.string.event_default_title) }
        } else {
            val parts = ArrayList<String>(2)
            if (prefs.showSourceName) parts.add(Sources.byId(Clock.currentId).labelText(this))
            if (prefs.showRtt) parts.add("${Clock.rttMs}ms")
            parts.joinToString("  ")
        }
        subText?.text = subTextLine
    }

    private fun startTicker() {
        stopTicker()
        if (ticker != null) return
        val r = object : Runnable {
            override fun run() {
                updateContent()
                handler.postDelayed(this, 33L)
            }
        }
        ticker = r
        handler.post(r)
    }

    private fun stopTicker() {
        ticker?.let { handler.removeCallbacks(it) }
        ticker = null
    }

    // ---------------- 触摸 ----------------

    private fun onTouch(ev: MotionEvent): Boolean {
        val p = params ?: return false
        val v = root ?: return false
        val slop = 8f * resources.displayMetrics.density

        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = p.x
                startY = p.y
                downX = ev.rawX
                downY = ev.rawY
                dragged = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                if (!dragged && (abs(dx) > slop || abs(dy) > slop)) dragged = true
                if (dragged && !prefs.lockPosition) {
                    p.x = startX + dx.toInt()
                    p.y = startY + dy.toInt()
                    try {
                        wm.updateViewLayout(v, p)
                    } catch (_: Exception) {
                    }
                    syncCloseHandlePosition()
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!dragged) {
                    if (prefs.haptic) {
                        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                    if (prefs.clickToApp) {
                        openApp()
                    }
                } else {
                    // 不管「记忆位置」开没开，手动拖过的位置都立刻落盘，避免重启回到默认点
                    prefs.posX = p.x
                    prefs.posY = p.y
                }
                return true
            }
        }
        return false
    }

    /** 主胶囊挪了，跟着 ✕ 一起挪 */
    private fun syncCloseHandlePosition() = placeCloseHandle()

    private fun openApp() {
        try {
            val i = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            startActivity(i)
        } catch (_: Exception) {
        }
    }

    // ---------------- 通知 ----------------

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            ch.description = getString(R.string.channel_desc)
            ch.setShowBadge(false)
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.overlay_notify_title))
            .setContentText(getString(R.string.overlay_notify_text))
            .setSmallIcon(R.drawable.ic_stat_clock)
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            // 通知栏里也能一键关掉：任何样式、任何位置都生效，不用回应用里翻开关
            .addAction(
                Notification.Action.Builder(
                    null,
                    getString(R.string.overlay_action_close),
                    PendingIntent.getService(
                        this,
                        2,
                        Intent(this, OverlayService::class.java).setAction(ACTION_HIDE),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                ).build()
            )
            .build()

    // ---------------- 生命周期 ----------------

    override fun onDestroy() {
        stopTicker()
        scope?.cancel()
        scope = null
        detachViews()
        instance = null
        runCatching {
            getSystemService(NotificationManager::class.java).cancel(NOTIFY_ID)
        }
        super.onDestroy()
    }
}

/**
 * 应用是否在前台。
 *
 * 超级岛只在离开应用后才出现：一回到应用里就收起，免得挡自己的界面。
 * 由 MainActivity 的 onStart / onStop 维护，两个服务都读它。
 */
object AppGate {
    @Volatile
    var visible: Boolean = false
}

object OverlayController {
    /**
     * 总开关在首页。悬浮窗与超级岛互相独立：
     * - 悬浮窗：总开关 + 「悬浮窗」开关
     * - 超级岛：总开关 + 「超级岛」开关，并且当前不在本应用里才出现
     */
    fun apply(ctx: Context) {
        val prefs = Prefs.get(ctx.applicationContext)
        val master = prefs.overlayOn
        val wantOverlay = master && prefs.overlayWindow
        val wantIsland = master && prefs.islandOn && !AppGate.visible

        if (wantOverlay) {
            runCatching { OverlayService.start(ctx) }
        } else {
            OverlayService.detachNow()
            OverlayService.stop(ctx)
        }
        if (wantIsland) {
            // 刚退到后台那一瞬可能撞上「后台不能启动前台服务」的限制，失败就稍后补一次
            runCatching { IslandService.start(ctx) }.onFailure { retryIsland(ctx) }
        } else {
            IslandService.stop(ctx)
        }
    }

    private fun retryIsland(ctx: Context) {
        Handler(Looper.getMainLooper()).postDelayed({
            val p = Prefs.get(ctx.applicationContext)
            if (p.overlayOn && p.islandOn && !AppGate.visible) {
                runCatching { IslandService.start(ctx) }
            }
        }, 1500L)
    }

    fun show(ctx: Context) {
        Prefs.get(ctx.applicationContext).overlayOn = true
        apply(ctx)
    }

    fun hide(ctx: Context) {
        Prefs.get(ctx.applicationContext).overlayOn = false
        OverlayService.detachNow()
        OverlayService.stop(ctx)
        IslandService.stop(ctx)
    }
}
