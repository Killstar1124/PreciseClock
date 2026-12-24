package com.preciseclock.lh.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import androidx.core.graphics.get
import androidx.core.graphics.withTranslation
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.text.SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE
import android.text.style.ForegroundColorSpan
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.preciseclock.lh.MainActivity
import com.preciseclock.lh.R
import com.preciseclock.lh.LocaleHelper
import com.preciseclock.lh.data.Events
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.time.Clock
import com.preciseclock.lh.time.Sources
import com.preciseclock.lh.time.SyncSupport
import com.preciseclock.lh.time.TimeFmt
import com.preciseclock.lh.time.labelText
import com.preciseclock.lh.ui.clockAndroidTypeface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 悬浮时钟：前台服务 + WindowManager 直接添加原生 View（比 ComposeView 稳，不依赖 LifecycleOwner）。
 */
class OverlayService : Service() {

    companion object {
        const val ACTION_SHOW = "com.preciseclock.lh.action.SHOW"
        const val ACTION_HIDE = "com.preciseclock.lh.action.HIDE"
        /** 通知栏「立即同步」：不必回应用，下拉点一下就能重新校准 */
        const val ACTION_SYNC = "com.preciseclock.lh.action.SYNC"
        /** 「按 prefs 里的坐标重新摆放」：重置位置 / 导入备份后让已挂载的窗口跟着挪 */
        const val EXTRA_REPOSITION = "com.preciseclock.lh.extra.REPOSITION"
        private const val CHANNEL_ID = "overlay_clock"
        private const val NOTIFY_ID = 1001
        /** 胶囊被前后台闸门收起时的兜底轮询间隔；不刷内容，只低频核一次挂载状态。 */
        private const val HIDDEN_TICK_MS = 500L

        /** 拖动时才出现的删除按钮：圆形直径与距底边距（dp）。往上挪避开系统手势区。 */
        private const val DELETE_TARGET_SIZE_DP = 56f
        private const val DELETE_TARGET_MARGIN_DP = 110f

        /** 通知栏「移动位置」：临时解锁拖动，方便不回应用就重新摆悬浮窗。 */
        const val ACTION_MOVE = "com.preciseclock.lh.action.MOVE"

        /** 通知栏触发移动后，临时解除位置锁定的时长。 */
        private const val MOVE_UNLOCK_MS = 5_000L

        /** 倒计时归零后进入精简态的时长，过后自动恢复完整显示。 */
        private const val COMPACT_DURATION_MS = 30_000L

        /** 精简态下边框流光的透明度，压暗以不抢抢购结果页的视觉。 */
        private const val COMPACT_BORDER_ALPHA = 0.25f

        /**
         * 当前存活的服务实例，供控制器在关闭时立即摘视图，不依赖 stopService 的时序。
         * 服务生命周期与应用进程同长，且 onDestroy 会清空它，属于受控的单例引用。
         */
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: OverlayService? = null

        /** 关闭开关时立即把已挂上的悬浮窗视图摘掉（视图不存在则空操作） */
        fun detachNow() {
            instance?.detachViews()
        }

        /** 依据 AppGate 同步主胶囊可见性；[rebuild] 为真时顺带重建掉挂载的旧窗口。 */
        fun syncGateNow(rebuild: Boolean = true) {
            instance?.syncGate(rebuild)
        }

        fun start(ctx: Context, reposition: Boolean = false) {
            val intent = Intent(ctx, OverlayService::class.java)
                .setAction(ACTION_SHOW)
                .putExtra(EXTRA_REPOSITION, reposition)
            ctx.startForegroundService(intent)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, OverlayService::class.java))
        }
    }

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs

    /** 应用内语言包裹后的 Context 缓存（切换语言后重建一次） */
    private var uiLang: String? = null
    private var uiCtx: Context? = null

    /**
     * 按应用内所选语言包裹过的 Context。
     *
     * Activity 侧由 attachBaseContext 包了，Service 没有包，直接 getString 拿到的是系统语言；
     * 于是「系统中文 + 应用内切英文」时，悬浮窗的通知、默认事件名、时间源名仍是中文。
     */
    private fun ui(): Context {
        val lang = prefs.appLang
        if (uiCtx == null || uiLang != lang) {
            uiCtx = LocaleHelper.wrap(this, lang)
            uiLang = lang
        }
        return uiCtx!!
    }

    private var root: View? = null
    /**
     * addView 后、attach 回调到达前的窗口处于"已挂上但 isAttachedToWindow 仍为 false"的窗口期。
     * syncGate 的掉挂载重建必须跳过这段窗口期，否则前后台切换会在刚建窗的瞬间误判掉挂载，
     * detach + addView 重建整窗、闪屏。attach 回调到达即清；超时兜底防止回调异常丢失后永不重建。
     */
    private var attachPending = false
    private val attachClear = Runnable { attachPending = false }
    /** 内容层：文字 / 点阵 / 关闭按钮所在的横向布局，背景与内边距都挂在它上面 */
    private var content: LinearLayout? = null
    private var dotView: DotClockView? = null
    private var timeText: TextView? = null
    private var subText: TextView? = null
    private var closeBtn: TextView? = null
    /** 米粒大小的校时状态点：校时中白闪、失败红、过期黄，正常隐藏 */
    private var syncDot: View? = null
    /** 副行是否启用（来源名/RTT 至少一个开着且非点阵样式）；副行隐藏时状态点也隐藏 */
    private var subRowEnabled = true
    /** 边缘流光描边层，叠在内容之上、不消费触摸事件 */
    private var borderFlow: BorderFlowView? = null
    private var params: WindowManager.LayoutParams? = null
    /** 透明穿透样式专用：胶囊本身点不中，所以单独挂一个可点的 ✕ 小窗 */
    private var closeHandle: TextView? = null
    private var closeParams: WindowManager.LayoutParams? = null
    /** closeHandle 是否已经挂到 WindowManager 上。
     *  不能用 isAttachedToWindow 判断：刚 addView 的那一帧 attach 回调还没跑完，
     *  标志仍为 false，会被误判成没挂载而重复 addView，抛 already-added。 */
    private var closeAdded = false

    private val handler = Handler(Looper.getMainLooper())

    /** 上一次 ticker 是按毫秒精度还是整秒精度跑的 */
    private var lastTickMillis = false
    private var scope: CoroutineScope? = null

    /**
     * 毫秒刷新对齐真实 vsync：原来 postDelayed(16L) 在 60Hz 上和 16.67ms 的 vsync
     * 周期错拍，毫秒跳不均匀；90/120Hz 屏又被钉死在 60fps。改用 Choreographer
     * 跟随屏幕刷新，既真正"跟随屏幕帧"，也不在两帧之间空转耗电。
     */
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            // 回调被触发即已被系统摘下，先复位再决定下一拍
            framePosted = false
            // 用 Clock.now()（回调执行时读 elapsedRealtime）算时间，不再用 frameTimeNanos。
            // frameTimeNanos 在部分设备上是 uptime（不含深度睡眠），与锚点的 elapsedRealtime
            // 基准不一致，手机睡一段时间后显示会差几十分钟甚至半小时——这是严重错误，
            // 宁可牺牲那几毫秒的渲染滞后补偿，也不能让时间不准。
            tickOnce(com.preciseclock.lh.time.Clock.now)
            scheduleNextFrame()
        }
    }
    private var framePosted = false
    /** 整秒模式/隐藏模式没有逐帧任务，用 handler 休眠到整秒边界或下一次闸门检查。 */
    private val handlerTick = object : Runnable {
        override fun run() {
            tickOnce()
            scheduleNextFrame()
        }
    }

    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0
    private var dragged = false

    /** 倒计时归零后进入精简态的截止单调时刻；0 表示不在精简态。 */
    private var compactUntilElapsed = 0L
    /** 上一帧是否有活动倒计时，用于检测归零瞬间。 */
    private var hadActiveEvent = false
    /** 上一帧的精简态，避免逐帧重复设置边框透明度。 */
    private var lastCompact = false
    /** 通知栏移动解锁的截止单调时刻；0 表示未解锁，拖动仍受 lockPosition 限制。 */
    private var moveUnlockUntilElapsed = 0L

    /** 明暗自适应：当前生效的配色（开启时为系统主题预设，否则为用户手设值）。 */
    @Volatile
    private var resolvedBg = 0
    @Volatile
    private var resolvedText = 0
    @Volatile
    private var resolvedMs = 0

    /**
     * 删除目标：平时不存在，开始拖动悬浮窗时才在屏幕下方冒出一个小圆 × 按钮，
     * 拖到它上面松手即删除；落入时放大变红提示。类似 dsh-go 宠物拖动时才出现 ×。
     * 纯展示窗口：FLAG_NOT_TOUCHABLE 让点击穿透到底下应用，不抢焦点、不吃触摸。
     */
    private var deleteTarget: DeleteTargetView? = null
    private var deleteTargetParams: WindowManager.LayoutParams? = null
    /** 删除目标在屏幕上的矩形，拖动时判断胶囊中心是否落入。 */
    private var deleteTargetRect: android.graphics.Rect? = null
    /** 拖动中已落入删除目标（用于放大/高亮反馈）。 */
    private var overDeleteTarget = false
    /** 删除目标的落入动画进度 0..1：0=默认，1=放大变红。用动画器平滑推进，避免大小瞬间跳变。 */
    private var deleteHighlightProgress = 0f
    private var deleteHighlightAnim: android.animation.ValueAnimator? = null

    /** 悬浮窗当前解析出的配色，供拖入删除时生成同色碎片（不含 ✕ 的红色）。 */
    private var resolvedOutlineColor: Int = Color.argb(200, 255, 190, 60)
    private var resolvedTextColor: Int = Color.WHITE
    private var resolvedMsColor: Int = Color.WHITE
    private var resolvedBgColor: Int = Color.TRANSPARENT
    /** 碎片发散层与动画器，退出/销毁时统一清理。 */
    private var shatterView: ShatterView? = null
    private var shatterAnim: android.animation.ValueAnimator? = null
    /** 1/2：收敛阶段动画与"正在退场"标志，退场期间屏蔽触摸、detach 时一并取消。 */
    private var convergeAnim: android.animation.ValueAnimator? = null
    private var shatterClosing = false
    /** 拖动合帧：一帧内多个 MOVE 只做一次 updateViewLayout，减少跨进程 IPC。 */
    private var dragPending = false
    private var dragTargetX = 0
    private var dragTargetY = 0
    private val dragFrameCallback = Choreographer.FrameCallback {
        dragPending = false
        val v = root ?: return@FrameCallback
        val p = params ?: return@FrameCallback
        if (p.x == dragTargetX && p.y == dragTargetY) return@FrameCallback
        p.x = dragTargetX
        p.y = dragTargetY
        runCatching { wm.updateViewLayout(v, p) }
        syncCloseHandlePosition()
        if ((prefs.dragToDelete || moveUnlockUntilElapsed > SystemClock.elapsedRealtime()) &&
            !prefs.pierceMode
        ) {
            highlightDeleteTarget(droppedOnDeleteTarget(p, v))
            applyDragApproach(p, v)
        }
    }
    /** 6：删除圆呼吸动画。3：淡入动画存引用，快速开关拖动时Cancel避免打架。 */
    private var deleteBreathAnim: android.animation.ValueAnimator? = null
    private var deleteAppearAnim: android.animation.ValueAnimator? = null
    /** 6：锁定态回弹动画，detach 时取消。 */
    private var reboundAnim: android.animation.ValueAnimator? = null
    /** 上一帧写入视图的主文字，内容相同则跳过 setValue，减少逐帧重绘。 */
    private var lastMainText: String? = null
    /** 副行文字守卫，避免逐帧 setText 触发重排。 */
    private var lastSubText: String? = null
    /** 1：复用 Spannable 与 Span，避免每帧 new 对象。 */
    private val mainSpanned = android.text.SpannableStringBuilder()
    private var msSpan = ForegroundColorSpan(Color.WHITE)
    private var msSpanColor = Color.WHITE
    /** 上一次 ✕ 定位时的文字，独立于文字更新判据，保证穿透模式每次文字变化都重新定位。 */
    private var lastHandleText: String? = null

    /** 2：按当前屏幕尺寸与位置设置，重算删除圆窗口坐标与判定矩形（旋转/分屏后调用）。 */
    private fun placeDeleteTarget() {
        val p = deleteTargetParams ?: return
        val v = deleteTarget ?: return
        val dp = resources.displayMetrics.density
        val margin = (DELETE_TARGET_MARGIN_DP * dp).toInt()
        val sh = resources.displayMetrics.heightPixels
        val sw = resources.displayMetrics.widthPixels
        val baseRadius = DELETE_TARGET_SIZE_DP * dp / 2f
        val centerY = sh - margin - baseRadius
        val centerX = when (prefs.deleteTargetPos) {
            1 -> margin + baseRadius
            2 -> sw - margin - baseRadius
            else -> sw / 2f
        }
        p.x = (centerX - p.width / 2f).toInt()
        p.y = (centerY - p.height / 2f).toInt()
        runCatching { wm.updateViewLayout(v, p) }
        updateDeleteTargetRect()
    }

    /** 固定删除圆的视觉中心与当前判定矩形（半径取自画布实际绘制值，与视觉完全一致）。 */
    private fun updateDeleteTargetRect() {
        val p = deleteTargetParams ?: return
        val v = deleteTarget ?: return
        val cx = p.x + p.width / 2f
        val cy = p.y + p.height / 2f
        val half = v.visualRadius()
        deleteTargetRect = android.graphics.Rect(
            (cx - half).toInt(), (cy - half).toInt(),
            (cx + half).toInt(), (cy + half).toInt(),
        )
    }

    /** 开始拖动时才挂上删除按钮。 */
    private fun showDeleteTarget(force: Boolean = false) {
        if (deleteTarget != null) return
        if (!force && !prefs.dragToDelete) return
        if (!Settings.canDrawOverlays(this)) return
        val dp = resources.displayMetrics.density
        // 窗口给足画布余量（160dp），圆心画在窗口正中，半径由 Canvas 按动画直接算，永不裁边。
        val size = (160f * dp).toInt()
        val baseRadius = DELETE_TARGET_SIZE_DP * dp / 2f
        val view = DeleteTargetView(this, baseRadius, dp).apply { appear = 0f }
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        try {
            wm.addView(view, lp)
            deleteTarget = view
            deleteTargetParams = lp
            overDeleteTarget = false
            deleteHighlightProgress = 0f
            placeDeleteTarget()
            // 3：淡入动画存引用，避免与后续呼吸/新删除圆打架。
            deleteAppearAnim?.cancel()
            android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 180L
                interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener { anim ->
                    view.appear = anim.animatedValue as Float
                    updateDeleteTargetRect()
                }
                deleteAppearAnim = this
                start()
            }
            // 6：静止拖动时轻微呼吸（±3%），提示可拖过来；落入高亮时暂停复用。
            startDeleteBreath()
        } catch (e: Exception) {
            deleteTarget = null
            deleteTargetParams = null
            deleteTargetRect = null
            com.preciseclock.lh.CrashReporter.note(this, "overlay/delete-target", e)
        }
    }

    /** 8：创建并复用删除圆呼吸动画（淡入结束后启动，落入高亮时 pause/resume）。 */
    private fun startDeleteBreath() {
        val v = deleteTarget ?: return
        // 7：快速反复拖动时若淡入尚未结束，先取消它再启动呼吸，避免争抢 appear。
        deleteAppearAnim?.cancel()
        deleteAppearAnim = null
        v.appear = 1f
        deleteBreathAnim?.cancel()
        android.animation.ValueAnimator.ofFloat(0.97f, 1.03f).apply {
            startDelay = 200L
            duration = 1100L
            repeatMode = android.animation.ValueAnimator.REVERSE
            repeatCount = android.animation.ValueAnimator.INFINITE
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
            addUpdateListener { anim ->
                if (!overDeleteTarget) {
                    v.appear = anim.animatedValue as Float
                    updateDeleteTargetRect()
                }
            }
            deleteBreathAnim = this
            start()
        }
    }

    /**
     * 落入删除按钮时放大、变红，作为「松手就删」反馈。
     * 用 ValueAnimator 平滑推进 [deleteHighlightProgress]，每帧同步尺寸与颜色，
     * 避免原来直接 updateViewLayout 换背景造成的瞬间跳变。
     */
    private fun highlightDeleteTarget(on: Boolean) {
        if (overDeleteTarget == on) return
        overDeleteTarget = on
        if (on) {
            // 4/7：进入吸附圈——暂停复用中的呼吸动画、恢复满尺寸、轻震提示松手即删
            deleteBreathAnim?.pause()
            deleteTarget?.appear = 1f
            updateDeleteTargetRect()
            if (prefs.haptic) {
                (deleteTarget ?: root)?.performHapticFeedback(
                    HapticFeedbackConstants.KEYBOARD_TAP
                )
            }
        } else {
            // 8：离开吸附圈优先 resume 已有呼吸动画，不重建对象
            val existing = deleteBreathAnim
            if (existing != null && existing.isRunning) {
                existing.resume()
            } else {
                startDeleteBreath()
            }
        }
        deleteHighlightAnim?.cancel()
        val target = if (on) 1f else 0f
        android.animation.ValueAnimator.ofFloat(deleteHighlightProgress, target).apply {
            duration = 180L
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener { anim ->
                deleteHighlightProgress = anim.animatedValue as Float
                applyDeleteTargetStyle(deleteHighlightProgress)
            }
            deleteHighlightAnim = this
            start()
        }
    }

    /** 按落入进度 0..1 更新删除圆的绘制半径与配色（Canvas 直接画，永不裁边）。 */
    private fun applyDeleteTargetStyle(p: Float) {
        val v = deleteTarget ?: return
        v.progress = p
        updateDeleteTargetRect()
    }

    /** 6：从悬浮窗真实绘制像素采样颜色，碎片完全还原当前实际外观（含流光渐变）。 */
    private fun sampleHostColors(host: View): List<Int>? {
        val w = host.width
        val h = host.height
        if (w <= 0 || h <= 0) return null
        return runCatching {
            val sw = w.coerceAtMost(64)
            val sh = h.coerceAtMost(64)
            val bmp = androidx.core.graphics.createBitmap(sw, sh, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.scale(sw / w.toFloat(), sh / h.toFloat())
            host.draw(canvas)
            val out = LinkedHashSet<Int>()
            // 沿水平中线采样（文字/轮廓/流光集中处），以及四角边缘（描边）。
            for (i in 0 until 16) {
                val x = (i * (sw - 1) / 15f).toInt()
                for (y in listOf(sh / 2, 2, sh - 3)) {
                    val c = bmp[x, y.coerceIn(0, sh - 1)]
                    if (Color.alpha(c) > 80) out.add(c)
                }
            }
            bmp.recycle()
            out.toList().take(8)
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    /** 碎片用色提亮：低透明或不仿射的暗描边色向白色提一档，保留色相但保证可见。 */
    private fun brightenForShard(color: Int): Int {
        val a = Color.alpha(color).coerceAtLeast(230)
        val toWhite = 0.38f
        val r = (Color.red(color) + (255 - Color.red(color)) * toWhite).toInt()
        val g = (Color.green(color) + (255 - Color.green(color)) * toWhite).toInt()
        val b = (Color.blue(color) + (255 - Color.blue(color)) * toWhite).toInt()
        return Color.argb(a, r, g, b)
    }

    private fun hideDeleteTarget() {
        deleteAppearAnim?.cancel()
        deleteAppearAnim = null
        deleteBreathAnim?.cancel()
        deleteBreathAnim = null
        deleteHighlightAnim?.cancel()
        deleteHighlightAnim = null
        deleteTarget?.let { v -> runCatching { wm.removeView(v) } }
        deleteTarget = null
        deleteTargetParams = null
        deleteTargetRect = null
        overDeleteTarget = false
        deleteHighlightProgress = 0f
    }

    /**
     * 落入删除目标后的「碎片发散」退场：悬浮窗本体立即隐藏，在原位生成一组以
     * 轮廓色为主的细碎光屑，向四周炸开、旋转、缩小淡出；✕ 同步放大淡出（红色只属于 ✕）。
     * 全部结束后才真正 closeWindowOnly。
     */
    private fun animateShatterThenClose(
        onEnd: () -> Unit,
        burstCenter: Pair<Float, Float>? = null,
        burstRadius: Float? = null,
    ) {
        val host = root
        val p = params
        if (host == null || p == null) {
            hideDeleteTarget()
            onEnd()
            return
        }
        // 爆点优先取显式传入（穿透模式的独立 ✕ 小窗），否则取 ✕ 删除圆中心。
        val dr = deleteTargetRect
        val dp = resources.displayMetrics.density
        val deleteCx = burstCenter?.first ?: dr?.centerX()?.toFloat()
            ?: (resources.displayMetrics.widthPixels / 2f)
        val deleteCy = burstCenter?.second ?: dr?.centerY()?.toFloat()
            ?: (resources.displayMetrics.heightPixels - 56f * dp)
        val ringRadius = burstRadius ?: (dr?.width()?.toFloat()
            ?: (DELETE_TARGET_SIZE_DP * 1.35f * dp)) * 0.5f

        // 6：收敛前先采样真实像素色（收敛会改 alpha，之后采样会偏暗）。
        val sampledColors = sampleHostColors(host)
        // 1：穿透模式的独立 ✕ 小窗先隐藏，由碎片接替退场。
        if (prefs.pierceMode) closeHandle?.visibility = View.INVISIBLE
        // 2：退场期间屏蔽触摸，避免与拖动打架；7：松手删除给一次稍重震。
        shatterClosing = true
        if (prefs.haptic) {
            val feedback = if (android.os.Build.VERSION.SDK_INT >= 30)
                HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.KEYBOARD_TAP
            (deleteTarget ?: host).performHapticFeedback(feedback)
        }
        // 1：收敛动画存引用，detachViews 可取消，避免中途销毁后回调再加碎片窗。
        convergeAnim?.cancel()
        val startX = p.x
        val startY = p.y
        val hostCx = startX + host.width / 2f
        val hostCy = startY + host.height / 2f
        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 120L
            interpolator = android.view.animation.AccelerateInterpolator()
            addUpdateListener { anim ->
                val c = anim.animatedValue as Float
                val np = params ?: return@addUpdateListener
                np.x = (startX + (deleteCx - hostCx) * c).toInt()
                np.y = (startY + (deleteCy - hostCy) * c).toInt()
                runCatching { wm.updateViewLayout(host, np) }
                host.scaleX = 1f - 0.45f * c
                host.scaleY = 1f - 0.45f * c
                host.alpha = 1f - 0.8f * c
            }
            addListener(object : android.animation.Animator.AnimatorListener {
                override fun onAnimationCancel(a: android.animation.Animator) {
                    convergeAnim = null
                    // 3：中断时把窗口坐标与缩放一起回滚，避免停在收敛半路。
                    val np = params
                    if (np != null) {
                        np.x = startX; np.y = startY
                        runCatching { wm.updateViewLayout(host, np) }
                    }
                    host.scaleX = 1f; host.scaleY = 1f; host.alpha = 1f
                }
                override fun onAnimationStart(a: android.animation.Animator) {}
                override fun onAnimationEnd(a: android.animation.Animator) {
                    convergeAnim = null
                    if (root == null) return // 已被 detach，不再加碎片窗
                    launchShatter(host, deleteCx, deleteCy, ringRadius, dp, sampledColors, onEnd)
                }
                override fun onAnimationRepeat(a: android.animation.Animator) {}
            })
            convergeAnim = this
            start()
        }
    }

    /** 收敛结束后的碎片炸开：起势弹入 + 三批层次 + 20% 径向光条。 */
    private fun launchShatter(
        host: View,
        deleteCx: Float,
        deleteCy: Float,
        ringRadius: Float,
        dp: Float,
        sampledColors: List<Int>?,
        onEnd: () -> Unit,
    ) {
        host.visibility = View.INVISIBLE
        shatterAnim?.cancel()
        val sampled = sampledColors
        val palette = if (!sampled.isNullOrEmpty()) {
            // 6：优先用真实像素色，亮化保底后循环取用。
            sampled.map { brightenForShard(it) }
        } else {
            buildList {
                val brightOutline = brightenForShard(resolvedOutlineColor)
                repeat(6) { add(brightOutline) }
                repeat(2) { add(resolvedTextColor) }
                repeat(2) { add(resolvedMsColor) }
            }
        }
        val shardCount = prefs.shatterCount
        val shards = List(shardCount) { idx ->
            // 3：三批层次——内圈近快、主圈标准、外圈远慢。
            val layer = idx % 3
            val life = when (layer) { 0 -> 0.72f; 1 -> 0.9f; else -> 1f }
            val speedMul = when (layer) { 0 -> 0.55f; 1 -> 1f; else -> 1.45f }
            val sizeMul = when (layer) { 0 -> 0.75f; 1 -> 1f; else -> 1.25f }
            val ringMul = when (layer) { 0 -> 0.72f; 1 -> 0.95f; else -> 1.12f }
            val angleDeg = (idx * (360f / shardCount) + (Math.random() - 0.5) * 9f).toFloat()
            val angle = (angleDeg * (PI / 180f)).toFloat()
            val r0 = ringRadius * (ringMul + Math.random() * 0.14f).toFloat()
            val ca = cos(angle).toFloat()
            val sa = sin(angle).toFloat()
            val ox = deleteCx + ca * r0
            val oy = deleteCy + sa * r0
            val speed = (60f + Math.random() * 95f).toFloat() * dp * speedMul * (prefs.shatterSpeed / 100f)
            val tangent = ((Math.random() - 0.5) * 0.22).toFloat()
            ShatterView.Shard(
                x0 = ox, y0 = oy,
                vx = (ca - sa * tangent) * speed,
                vy = (sa + ca * tangent) * speed,
                rot0 = angleDeg,
                vRot = ((Math.random() - 0.5) * 260f).toFloat(),
                size = (3.2f + Math.random() * 4.0f).toFloat() * dp * sizeMul,
                color = palette[idx % palette.size],
                life = life,
                streak = (idx % 5 == 0), // 5：约 20% 细长径向光条
            )
        }
        val view = ShatterView(this, shards).apply { alpha = 0f; burst = 0f }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        try {
            wm.addView(view, lp)
            shatterView = view
        } catch (e: Exception) {
            com.preciseclock.lh.CrashReporter.note(this, "overlay/shatter-add", e)
            host.visibility = View.VISIBLE
            hideDeleteTarget()
            onEnd()
            return
        }

        // ✕ 同步放大淡出（Canvas 直接画，窗口有余量，永不裁圆）。
        deleteHighlightAnim?.cancel()
        val dt = deleteTarget
        if (dt != null) {
            android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 300L
                interpolator = android.view.animation.AccelerateInterpolator()
                addUpdateListener { anim ->
                    val t = anim.animatedValue as Float
                    dt.exitScale = 1f + 0.35f * t
                    dt.exitAlpha = 1f - t
                }
                start()
            }
        }

        // 1：起势——70ms 内从圆周内侧 0.6× 弹到 1× 并拉满亮度。
        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 70L
            interpolator = android.view.animation.OvershootInterpolator(1.2f)
            addUpdateListener { anim ->
                view.burst = (anim.animatedValue as Float).coerceIn(0f, 1f)
            }
            start()
        }

        shatterAnim?.cancel()
        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = prefs.shatterDuration.toLong()
            interpolator = android.view.animation.DecelerateInterpolator(1.2f)
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                view.alpha = 1f
                view.progress = t
            }
            addListener(object : android.animation.Animator.AnimatorListener {
                override fun onAnimationCancel(a: android.animation.Animator) = clearShatter()
                override fun onAnimationStart(a: android.animation.Animator) {}
                override fun onAnimationEnd(a: android.animation.Animator) {
                    clearShatter()
                    hideDeleteTarget()
                    shatterClosing = false
                    onEnd()
                }
                override fun onAnimationRepeat(a: android.animation.Animator) {}
            })
            shatterAnim = this
            start()
        }
    }

    /** 清理碎片层与动画器，兜底不留残窗。 */
    private fun clearShatter() {
        convergeAnim?.cancel()
        convergeAnim = null
        shatterAnim?.cancel()
        shatterAnim = null
        shatterView?.let { v -> runCatching { wm.removeView(v) } }
        shatterView = null
        shatterClosing = false
    }

    /** 6：拖动接近 ✕ 时，悬浮窗本体轻微缩小(1→0.94)、变淡(1→0.8)，给出"被吸住"的预感。 */
    private fun applyDragApproach(p: WindowManager.LayoutParams, v: View) {
        val r = deleteTargetRect
        if (r == null || !prefs.dragToDelete || prefs.pierceMode) {
            v.scaleX = 1f; v.scaleY = 1f; v.alpha = 1f
            return
        }
        val cx = p.x + v.width / 2f
        val cy = p.y + v.height / 2f
        val dx = cx - r.centerX()
        val dy = cy - r.centerY()
        val dist = kotlin.math.sqrt(dx * dx.toDouble() + dy * dy.toDouble()).toFloat()
        val range = 220f * resources.displayMetrics.density
        val approach = (1f - (dist / range).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val s = 1f - 0.06f * approach
        v.scaleX = s; v.scaleY = s
        v.alpha = 1f - 0.20f * approach
    }

    /** 4：吸附圈判定——胶囊中心进入 1.6× 删除圆半径即算落入，松手即删。 */
    private fun droppedOnDeleteTarget(p: WindowManager.LayoutParams, v: View): Boolean {
        val r = deleteTargetRect ?: return false
        val cx = p.x + v.width / 2f
        val cy = p.y + v.height / 2f
        val dx = cx - r.centerX()
        val dy = cy - r.centerY()
        val snapRadius = r.width() / 2f * (prefs.deleteSnapScale / 100f)
        return dx * dx + dy * dy <= snapRadius * snapRadius
    }

    override fun onCreate() {
        super.onCreate()
        RuntimeState.overlayServiceAlive = true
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
                    // 「毫秒」开关会改变刷新频率：从 33ms 切到整秒（或反过来）需要重建 ticker
                    restartTickerIfNeeded()
                    // 拖动中若关掉「拖到底部删除」，立即撤掉目标
                    if (!prefs.dragToDelete && deleteTarget != null) hideDeleteTarget()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE) {
            closeWindowOnly()
            return START_NOT_STICKY
        }
        startForeground(NOTIFY_ID, buildNotification())
        // 3：碎片收尾中途若收到新的显示/移动指令，先立即结束退场，避免新旧窗口与碎片重叠。
        if (shatterClosing) {
            clearShatter()
            hideDeleteTarget()
            detachViews()
            com.preciseclock.lh.data.Prefs.get(applicationContext).overlayWindowDismissed = false
        }
        if (intent?.action == ACTION_SYNC) {
            // 通知栏「立即同步」：先挂好通知（后台启动服务必须尽快 startForeground），再发起校准。
            OverlayController.syncNow(this)
            return START_STICKY
        }
        if (intent?.action == ACTION_MOVE) {
            // 通知栏「移动位置」：临时解除位置锁定，提示期间可拖动调整位置。
            moveUnlockUntilElapsed =
                SystemClock.elapsedRealtime() + MOVE_UNLOCK_MS
            // 7：移动位置模式也显示删除圆，给明确的拖动/删除反馈。
            if (!prefs.pierceMode) showDeleteTarget(force = true)
            return START_STICKY
        }
        if (root == null) {
            showOverlay()
        } else {
            applyStyle()
            // 重置位置 / 导入备份后，把已挂载的窗口挪到 prefs 记的新坐标；
            // 以前只改 prefs、窗口原地不动，得关掉再开才生效。
            if (intent?.getBooleanExtra(EXTRA_REPOSITION, false) == true) repositionToPrefs()
        }
        syncGate(rebuild = false)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** 悬浮窗自身的关闭：只摘掉悬浮窗视图，超级岛不受影响。 */
    private fun closeWindowOnly() {
        // 只临时收起当前悬浮窗视图，不修改「显示 → 悬浮窗」功能开关；超级岛不受影响。
        com.preciseclock.lh.data.Prefs.get(applicationContext).overlayWindowDismissed = true
        detachViews()
        stopSelf()
    }

    /** 总开关关闭：悬浮窗与超级岛一起收，和首页总开关行为一致（只走 Controller）。 */
    private fun closeAll() {
        closeWindowOnly()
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
        attachPending = false
        if (dragPending) {
            Choreographer.getInstance().removeFrameCallback(dragFrameCallback)
            dragPending = false
        }
        reboundAnim?.cancel()
        reboundAnim = null
        handler.removeCallbacks(attachClear)
        // 悬浮窗收起时把碎片层与底部删除目标一起摘掉，避免动画途中销毁留残窗
        clearShatter()
        hideDeleteTarget()
        root?.let { v -> runCatching { wm.removeView(v) } }
        closeHandle?.let { v ->
            v.visibility = View.INVISIBLE
            runCatching { wm.removeView(v) }
        }
        root = null
        content = null
        closeHandle = null
        closeParams = null
        closeAdded = false
        closeBtn = null
        timeText = null
        subText = null
        lastMainText = null
        lastHandleText = null
        dotView = null
        syncDot = null
        borderFlow?.stopAnimation()
        borderFlow = null
    }

    // ---------------- 悬浮窗 ----------------

    private fun windowFlags(): Int {
        var f = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        // 穿透模式开启时整窗不可触摸：所有点击落到底下 App，这行字只是看时间。
        // 关闭时正常接收触摸，可拖动、可点击。
        if (prefs.pierceMode) {
            f = f or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        if (prefs.keepScreenOn) {
            f = f or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        }
        return f
    }

    /**
     * 应用在前台时胶囊是 INVISIBLE，但窗口本身仍会吃掉落在它矩形内的点击，
     * 把屏幕右下角的悬浮钮挡住。所以前台态再叠一个 FLAG_NOT_TOUCHABLE 让整窗穿透。
     */
    private fun gatedFlags(): Int {
        val base = windowFlags()
        return if (AppGate.visible) {
            base or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            base
        }
    }

    private fun initialParams(): WindowManager.LayoutParams {
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            gatedFlags(),
            PixelFormat.TRANSLUCENT
        )
        p.gravity = Gravity.TOP or Gravity.START
        p.x = if (prefs.rememberPosition && prefs.posX >= 0) prefs.posX else 40
        p.y = if (prefs.rememberPosition && prefs.posY >= 0) prefs.posY else 300
        return p
    }

    /** 把已挂载窗口挪到 prefs 里的坐标（重置位置、导入备份后调用），并让 ✕ 跟着走。 */
    private fun repositionToPrefs() {
        val p = params ?: return
        val v = root ?: return
        p.x = if (prefs.posX >= 0) prefs.posX else 40
        p.y = if (prefs.posY >= 0) prefs.posY else 300
        clampPosition(p, v)
        try {
            wm.updateViewLayout(v, p)
        } catch (e: Exception) {
            com.preciseclock.lh.CrashReporter.note(this@OverlayService, "overlay/layout-init", e)
        }
        placeCloseHandle()
    }

    /**
     * 悬浮窗整套触摸逻辑在 [onTouch] 里，抬手未拖动时已经调用了 performClick（无障碍可识别为点击）；
     * lint 只静态检查 setOnTouchListener 的那个 lambda 里有没有 performClick，所以在方法上标注豁免。
     */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this)) {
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
            typeface = clockAndroidTypeface(prefs.clockFont, prefs.clockWeight, prefs, this@OverlayService)
            setTextColor(Color.WHITE)
            setShadowLayer(1.5f, 0f, 0f, Color.argb(120, 0, 0, 0))
            includeFontPadding = false
        }
        val sub = TextView(this).apply {
            setTextColor(Color.argb(200, 255, 255, 255))
            includeFontPadding = false
        }
        // 副行容器：延迟文字 + 其后的米粒状态点，同一水平行
        val subRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        // 米粒状态点：默认隐藏，只有校时中/失败/过期才出现；放在副行（网络延迟）后面
        val stateDot = View(this).apply {
            val size = (5 * dp).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginStart = (4 * dp).toInt()
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
            visibility = android.view.View.GONE
        }
        syncDot = stateDot
        subRow.addView(sub)
        subRow.addView(stateDot)
        column.addView(mainText)
        column.addView(subRow)

        val close = TextView(this).apply {
            text = "✕"
            setTextColor(Color.argb(150, 255, 255, 255))
            setPadding((10 * dp).toInt(), 0, (2 * dp).toInt(), 0)
        }
        close.setOnClickListener {
            // 悬浮窗上的 ✕ 只关悬浮窗，不动超级岛开关与服务。
            closeWindowOnly()
        }

        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * dp).toInt(), (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
        }
        val dot = DotClockView(this).apply {
            visibility = android.view.View.GONE
        }
        dotView = dot

        inner.addView(column)
        inner.addView(dot)
        inner.addView(close)
        inner.setOnTouchListener { _, ev -> onTouch(ev) }

        // 流光/辉光层作为兄弟视图铺满外层；构造/挂载失败时退回到只有内容层的布局，
        // 不能让这层新代码把整个悬浮窗窗口一起拖崩。初始边距为 0，applyStyle 按光效
        // 开关与范围动态预留，关闭光效时胶囊保持紧凑。
        val flow = runCatching {
            BorderFlowView(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
        }.getOrNull()
        borderFlow = flow

        // 外层 FrameLayout：内容层负责背景与内边距，辉光/轮廓层作为兄弟视图铺满外层。
        // 尺寸由内容层决定：普通 FrameLayout 里 MATCH_PARENT 的子视图会按父级
        // AT_MOST 规格撑到整屏，把 wrap 内容的胶囊撑成近全屏大卡片，故用 ContentSizedFrame。
        val frame = ContentSizedFrame(this, 0)
        frame.addView(inner)
        if (flow != null) frame.addView(flow)
        content = inner
        root = frame

        timeText = mainText
        subText = sub
        closeBtn = close

        val p = initialParams()
        params = p
        // 挂上窗口到 attach 回调之间标记为 pending，syncGate 据此跳过掉挂载重建判断。
        attachPending = true
        frame.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                handler.removeCallbacks(attachClear)
                attachPending = false
            }
            override fun onViewDetachedFromWindow(v: View) = Unit
        })
        try {
            wm.addView(frame, p)
            // 兜底：某些 ROM 的 attach 回调可能迟到或不来，1s 后无论如何清掉 pending，
            // 保证真掉挂载时 syncGate 仍能重建。
            handler.removeCallbacks(attachClear)
            handler.postDelayed(attachClear, 1_000L)
        } catch (e: Exception) {
            attachPending = false
            stopSelf()
            return
        }

        applyStyle()
        startTicker()
    }

    private fun applyStyle() {
        val container = content ?: return
        val p = params ?: return
        val dp = resources.displayMetrics.density
        val style = prefs.overlayStyle

        // 明暗自适应：开启时按系统当前主题选一套预设配色，覆盖手设的底色/文字色，
        // 保证 pill / 点阵 / 穿透三种样式在任何壁纸与明暗下都有足够对比度。
        if (prefs.overlayAutoTheme) {
            val dark = (resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            resolvedBg = if (dark) 0xCC1F1F1F.toInt() else 0xE6FFFFFF.toInt()
            resolvedText = if (dark) 0xFFFFFFFF.toInt() else 0xFF1A1D24.toInt()
            resolvedMs = if (dark) 0xFF7DD8FF.toInt() else 0xFF2B6CB0.toInt()
        } else {
            resolvedBg = prefs.bgColor
            resolvedText = prefs.textColor
            resolvedMs = prefs.millisColor
        }

        // 描边颜色：开了外圈光效就用所选光效色描边（主体底色不动）；
        // 否则维持原来的解锁橙金边 / 锁定淡白边。
        val flowOn = prefs.borderFlowOn
        val resolvedFlowColor = resolveFlowColor()
        val strokeColor = when {
            flowOn -> withAlpha(resolvedFlowColor, if (prefs.lockPosition) 0.5f else 0.85f)
            !prefs.lockPosition -> Color.argb(200, 255, 190, 60)
            style == "pill" -> Color.argb(46, 255, 255, 255)
            style == "dot" -> Color.argb(40, 255, 255, 255)
            else -> Color.argb(28, 255, 255, 255)
        }
        // 开了光效时，描边统一交给流光层（主边 + 柔晕），本体背景不再重复描边，避免贴边三道叠加显厚；
        // 关了光效才由本体背景自己描一圈淡边。
        val strokeW = if (flowOn) 0 else (1 * dp).toInt()
        // 存下当前轮廓/文字/毫秒/底色，供「拖入删除」生成同色碎片。
        resolvedOutlineColor = if (flowOn) resolvedFlowColor else strokeColor
        resolvedTextColor = resolvedText
        resolvedMsColor = resolvedMs
        resolvedBgColor = resolvedBg

        when (style) {
            "pill" -> {
                // 透明胶囊：没有实心底，只有一圈极淡描边。
                // 穿透模式的 ✕ 是独立小窗，紧贴时间文字右侧摆放。右侧留白只需容纳
                // ✕ 框（18dp）+ 2dp 间隙，别再按字形宽度多留，否则胶囊被拉长、出现两个数字的空隙。
                val padEnd = (10 * dp).toInt() +
                    if (prefs.pierceMode) (10 * dp).toInt() else 0
                container.setPadding(
                    (10 * dp).toInt(), (6 * dp).toInt(), padEnd, (6 * dp).toInt()
                )
                container.background = GradientDrawable().apply {
                    cornerRadius = 22 * dp
                    setColor(resolvedBg)
                    setStroke(strokeW, strokeColor)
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
                    setColor(resolvedBg)
                    setStroke(strokeW, strokeColor)
                }
                timeText?.visibility = android.view.View.GONE
                dotView?.apply {
                    visibility = android.view.View.VISIBLE
                    dotColor = resolvedText
                    msColor = resolvedMs
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        (prefs.fontSize * 3.2f * dp).toInt()
                    )
                }
                closeBtn?.visibility = android.view.View.GONE
            }
            else -> {
                // 磨砂玻璃卡片：20dp 大圆角，顶部轻微提亮做出玻璃高光，细白描边收边。
                container.setPadding(
                    (14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt()
                )
                container.background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(lighten(resolvedBg, 0.14f), resolvedBg)
                ).apply {
                    cornerRadius = 20 * dp
                    setStroke(strokeW, strokeColor)
                }
                timeText?.visibility = android.view.View.VISIBLE
                dotView?.visibility = android.view.View.GONE
                closeBtn?.visibility = android.view.View.GONE
            }
        }

        timeText?.apply {
            textSize = prefs.fontSize.toFloat()
            // pill 不再强制等宽：跟随用户在外观页选的 clock_font（选「等宽」时仍是等宽）。
            typeface = clockAndroidTypeface(prefs.clockFont, prefs.clockWeight, prefs, this@OverlayService)
            setTextColor(resolvedText)
        }
        subRowEnabled = style != "dot" && (prefs.showSourceName || prefs.showRtt)
        subText?.apply {
            textSize = (prefs.fontSize * 0.45f).coerceAtLeast(9f)
            setTextColor(if (prefs.subColor == 0) withAlpha(resolvedText, 0.75f) else prefs.subColor)
            visibility = if (subRowEnabled) android.view.View.VISIBLE else android.view.View.GONE
        }

        // 透明穿透样式的窗口整体 FLAG_NOT_TOUCHABLE，胶囊里的 ✕ 永远收不到点击，
        // 所以另挂一个小圆点窗口专门负责「关掉悬浮窗」。
        syncCloseHandle(style)

        // 辉光层是叠加在内容上的纯绘制视图；它自身抛异常不能拖垮主胶囊和窗口，
        // 单独兜住，失败时退回到无辉光的常态。边距随开关/范围动态预留。
        runCatching {
            val flow = borderFlow ?: return@runCatching
            flow.apply {
                visibility = if (flowOn) View.VISIBLE else View.GONE
                flowColor = resolvedFlowColor
                mixColors = if (prefs.borderFlowMulti) prefs.borderFlowMix else emptyList()
                flowRange = prefs.borderFlowSpeed
                animSpeed = prefs.borderFlowAnimSpeed
                stateAlpha = if (prefs.lockPosition) 0.6f else 1f
                cornerRadiusPx = when (style) {
                    "pill" -> 22 * dp
                    "dot" -> 18 * dp
                    else -> 20 * dp
                }
                val pad = if (flowOn) requiredPadPx() else 0
                insetPx = pad
                (root as? ContentSizedFrame)?.setPad(pad)
                refreshGeometry()
            }
            if (flowOn) flow.startAnimation() else flow.stopAnimation()
            // 边距/尺寸刚调整过，等下一帧布局完成后再对准 ✕，避免停在旧坐标上
            root?.post { placeCloseHandle() }
        }

        p.flags = gatedFlags()
        // 挂到 WindowManager 的是外层 frame（root），布局参数必须更新它；
        // 之前重构后误把内层内容视图 container 传进去，窗口位置/尺寸刷新不生效。
        val mounted = root
        if (mounted != null) {
            try {
                wm.updateViewLayout(mounted, p)
            } catch (e: Exception) {
                com.preciseclock.lh.CrashReporter.note(this@OverlayService, "overlay/layout-move", e)
            }
        }

        updateContent()
    }

    private fun withAlpha(color: Int, ratio: Float): Int {
        val a = (Color.alpha(color) * ratio).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    /**
     * 主时间分段着色：只给小数点之后的毫秒数字上色，小数点本身仍是文字颜色。
     * 倒计时串不含小数点，整段保持主色；点后不是数字（异常格式）时也不拆段。
     */
    private fun styledMainText(raw: String): CharSequence {
        val dot = raw.lastIndexOf('.')
        if (dot < 0 || dot == raw.lastIndex) return raw
        if (!raw[dot + 1].isDigit()) return raw
        // 1：复用 builder 与 Span，只改内容/颜色/区间，零逐帧分配。
        mainSpanned.clear()
        mainSpanned.append(raw)
        if (msSpanColor != resolvedMs) {
            msSpan = ForegroundColorSpan(resolvedMs)
            msSpanColor = resolvedMs
        }
        mainSpanned.setSpan(msSpan, dot + 1, raw.length, SPAN_EXCLUSIVE_EXCLUSIVE)
        return mainSpanned
    }

    /** 朝白色提亮一点，用于玻璃卡片顶部高光；保留原透明度。 */
    private fun lighten(color: Int, ratio: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * ratio).toInt()
        val g = (Color.green(color) + (255 - Color.green(color)) * ratio).toInt()
        val b = (Color.blue(color) + (255 - Color.blue(color)) * ratio).toInt()
        return Color.argb(Color.alpha(color), r, g, b)
    }

    /** 解析光效颜色：0 = 自动跟随应用强调色，否则用预设色。 */
    private fun resolveFlowColor(): Int =
        if (prefs.borderFlowColor == 0) accentColor() else prefs.borderFlowColor

    /** 读取主题强调色（colorAccent），读不到回落蓝色。 */
    private fun accentColor(): Int = runCatching {
        val ta = obtainStyledAttributes(intArrayOf(android.R.attr.colorAccent))
        val c = ta.getColor(0, 0xFF3B7DF5.toInt())
        ta.recycle()
        c
    }.getOrDefault(0xFF3B7DF5.toInt())

    /**
     * 穿透模式的关闭按钮。
     *
     * 该样式整个窗口都是 FLAG_NOT_TOUCHABLE（点击必须落到底下的抢购 App），
     * 所以胶囊里的 ✕ 收不到触摸。这里另挂一个极小的透明窗口，
     * 位置正好压在胶囊内部右侧 ✕ 的那块区域上，看上去就是胶囊里的一个 ✕。
     */
    private fun syncCloseHandle(style: String) {
        val need = prefs.pierceMode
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
        // ✕ 框尽量小（18dp），字形居中，减少两侧多余留白
        val size = (18 * dp).toInt()
        if (closeHandle == null) {
            closeHandle = TextView(this).apply {
                text = "✕"
                setTextColor(Color.argb(160, 255, 255, 255))
                textSize = 13f
                gravity = Gravity.CENTER
                includeFontPadding = false
                // 先隐藏：等胶囊测量完、坐标对准到胶囊右侧后再显示，
                // 避免小窗先挂在默认左上角 (0,0) 闪一下再跳过去
                visibility = View.INVISIBLE
                // 不画底、不描边：看起来就是胶囊里原有的那个 ✕
                setOnClickListener {
                    // 1：穿透样式的独立 ✕ 小窗同样走碎片退场，爆点取 ✕ 小窗中心。
                    val cp = closeParams
                    val center = if (cp != null) (cp.x + cp.width / 2f) to (cp.y + cp.height / 2f) else null
                    animateShatterThenClose(
                        onEnd = { closeWindowOnly() },
                        burstCenter = center,
                        burstRadius = (size / 2f) * 1.2f,
                    )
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
            } catch (e: Exception) {
                com.preciseclock.lh.CrashReporter.note(this@OverlayService, "overlay/layout-close", e)
            }
            // 穿透模式切换会改胶囊右侧留白，宽度下一帧才更新；布局完成后再对准一次 ✕
            root?.post { placeCloseHandle() }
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
        // 按时间文字的实际右边缘放 ✕（而非胶囊边缘），留 2dp 间隙，紧贴毫秒不拉长胶囊。
        // 用同一窗口内两个 view 的屏幕坐标差求文字相对 root 的位移；宽度未就绪时退回胶囊右缘。
        val tv = timeText
        val textRight = if (tv != null && tv.width > 0 && root != null) {
            val tvLoc = IntArray(2)
            val rootLoc = IntArray(2)
            tv.getLocationOnScreen(tvLoc)
            root!!.getLocationOnScreen(rootLoc)
            (tvLoc[0] - rootLoc[0]) + tv.width
        } else {
            w - (12 * dp).toInt()
        }
        cp.x = main.x + textRight + (2 * dp).toInt()
        cp.y = main.y + (h - cp.height) / 2
        closeHandle?.let {
            it.visibility = View.VISIBLE
            try {
                wm.updateViewLayout(it, cp)
            } catch (e: Exception) {
                com.preciseclock.lh.CrashReporter.note(this@OverlayService, "overlay/layout-handle", e)
            }
        }
    }

    private fun updateContent(now: Long = com.preciseclock.lh.time.Clock.now) {
        // 同一帧只取一次校正时间：此前主文本、事件判断各取一次，
        // 在 tick 边界可能毫秒位与事件状态来自不同瞬间，看起来会跳。
        val activeEvent = Events.active(now)
        val elapsed = SystemClock.elapsedRealtime()
        // 倒计时归零检测：上一帧还有活动事件、这一帧没了，进入精简态一段时间，
        // 收起副行、压暗边框，抢购发生后不挡结果页。
        if (hadActiveEvent && activeEvent == null && compactUntilElapsed == 0L) {
            compactUntilElapsed = elapsed + COMPACT_DURATION_MS
        }
        val eventStateChanged = hadActiveEvent != (activeEvent != null)
        hadActiveEvent = activeEvent != null
        // 事件激活/结束会改变 needsMillisecondTick()（倒计时走整秒、毫秒时钟走 16ms）。
        // 原来只在 prefs 变化时 restart，事件状态变了却没重置节拍：激活时毫秒逐帧空转、
        // 结束后又停在整秒刷新，毫秒时钟要等下次改设置才恢复。这里主动跟随事件状态切换。
        if (eventStateChanged) restartTickerIfNeeded()
        val inCompact = compactUntilElapsed > elapsed && activeEvent == null

        val mainText = if (activeEvent != null) {
            Events.countdownText(activeEvent.targetMillis, now)
        } else {
            TimeFmt.format(now, prefs.format)
        }
        // 逐帧回调下只有文本真正变化才 setValue，避免相同内容触发 TextView 重绘与请求布局。
        if (mainText != lastMainText) {
            timeText?.text = styledMainText(mainText)
            dotView?.text = mainText
            lastMainText = mainText
        }
        // 穿透模式下文字变化会改变宽度（位数相同字宽也可能不同，如 .7→.10），
        // ✕ 跟着贴到新右缘。只在内容变化时重定位，避免逐帧 getLocationOnScreen 的开销。
        if (prefs.pierceMode && closeHandle != null && mainText != lastHandleText) {
            lastHandleText = mainText
            placeCloseHandle()
        }

        val subTextLine = if (activeEvent != null) {
            // 倒计时进行时副行只留事件名，收起时间源与 RTT；标题留空用默认名兜底。
            activeEvent.title.ifBlank { ui().getString(R.string.event_default_title) }
        } else if (inCompact) {
            // 精简态：副行收起，不显示时间源与 RTT，避免抢完还挂着多余信息。
            ""
        } else {
            val parts = ArrayList<String>(2)
            if (prefs.showSourceName) parts.add(Sources.byId(Clock.currentId).labelText(ui()))
            if (prefs.showRtt) parts.add("${Clock.rttMs}ms")
            parts.joinToString("  ")
        }
        if (subTextLine != lastSubText) {
            subText?.text = subTextLine
            lastSubText = subTextLine
        }
        // 精简态压暗边框流光，恢复时还原；只在状态变化时改，避免逐帧设置。
        if (inCompact != lastCompact) {
            lastCompact = inCompact
            borderFlow?.let {
                it.stateAlpha = if (inCompact) COMPACT_BORDER_ALPHA
                else if (prefs.lockPosition) 0.6f else 1f
            }
        }
        updateSyncDot(now)
    }

    /** 米粒状态点：校时中白闪、失败红、过期黄，正常隐藏。只在可见时刷新。 */
    private fun updateSyncDot(now: Long) {
        val v = syncDot ?: return
        // 失败红只在时效内有效：一次失败后若长期没成功、lastError 一直不清，
        // 旧逻辑会让红点永久压制「过期黄」。超过校准时效的失败按过期处理。
        val errAt = com.preciseclock.lh.time.Clock.lastErrorAt
        val hasRecentError = com.preciseclock.lh.time.Clock.lastError.isNotBlank() &&
            com.preciseclock.lh.time.SyncSupport.errorStillFresh(errAt, now)
        val state = com.preciseclock.lh.time.SyncSupport.dotState(
            syncing = com.preciseclock.lh.time.Clock.syncing,
            hasError = hasRecentError,
            lastSyncAt = com.preciseclock.lh.time.Clock.lastSyncAt,
            nowMs = now
        )
        if (!subRowEnabled || state == com.preciseclock.lh.time.SyncSupport.DotState.Hidden) {
            if (v.visibility != View.GONE) v.visibility = View.GONE
            return
        }
        val color = when (state) {
            com.preciseclock.lh.time.SyncSupport.DotState.Syncing -> {
                // 校时中：按 250ms 明暗交替，提示"时间还在校准"
                if ((now / 250L) % 2L == 0L) Color.WHITE else Color.argb(70, 255, 255, 255)
            }
            com.preciseclock.lh.time.SyncSupport.DotState.Failed -> Color.rgb(0xE5, 0x39, 0x35) // 红
            com.preciseclock.lh.time.SyncSupport.DotState.Stale -> Color.rgb(0xFF, 0x9F, 0x0A) // 黄
            else -> Color.TRANSPARENT
        }
        if (v.visibility != View.VISIBLE) v.visibility = View.VISIBLE
        (v.background as? GradientDrawable)?.setColor(color)
    }

    /** 毫秒模式固定 16ms 节拍稳定刷新；秒模式只在下个校正整秒边界刷新。 */
    private fun needsMillisecondTick(): Boolean =
        Events.active(Clock.now) == null && prefs.format.contains('S')

    /**
     * App 回到前台时收起胶囊，退到后台时再显示（和超级岛走同一道闸门）。
     *
     * [rebuild] 为真时：若旧视图已被系统摘掉、引用却还挂着，就重建一次窗口，
     * 避免回后台后空挂旧引用、胶囊再也不出现。ticker 周期调用时传 false，
     * 刚 addView 还没走完 attach 回调的瞬间不能据此判定掉挂载，免得反复重建。
     */
    private fun syncGate(rebuild: Boolean) {
        val r = root ?: return
        // 只有「确实已挂上过、现在掉挂载」才重建。刚 addView 还没走完 attach 的窗口期
        // （attachPending=true）isAttachedToWindow 也是 false，但不是掉挂载，重建只会闪屏。
        if (rebuild && !attachPending && !r.isAttachedToWindow) {
            showOverlay()
            return
        }
        // 用 INVISIBLE 而不是 GONE：GONE 会让 wrap_content 的窗口缩到 0，
        // 再次显示时要重新测量 + 重建 surface，真机上能看到近 1 秒的空窗；
        // INVISIBLE 保留尺寸与 surface，切回来当帧就可见。
        //
        // 但 INVISIBLE 只让 View 不接收触摸，窗口本身仍然吃掉落在它矩形内的点击，
        // 于是应用内的悬浮钮会被这颗"隐身"的胶囊挡住而点不动。
        // 收起时额外加 FLAG_NOT_TOUCHABLE，把窗口整块变成穿透，点击照常落到应用上。
        val vis = if (AppGate.visible) View.INVISIBLE else View.VISIBLE
        if (r.visibility != vis) {
            r.visibility = vis
            // 父 View 变 INVISIBLE 不会触发 BorderFlowView.onVisibilityChanged，
            // 流光的 30fps handler 会一直空转；随门控一起启停，前台期间真正零绘制。
            if (prefs.borderFlowOn) {
                if (vis == View.VISIBLE) borderFlow?.startAnimation()
                else borderFlow?.stopAnimation()
            }
        }
        RuntimeState.overlayVisible = vis == View.VISIBLE
        closeHandle?.let { if (it.visibility != vis) it.visibility = vis }
        // 底部删除目标随胶囊一起隐现：应用在前台时不该留一个 × 在屏幕上
        deleteTarget?.let { if (it.visibility != vis) it.visibility = vis }
        val p = params ?: return
        val wantFlags = gatedFlags()
        if (p.flags != wantFlags) {
            p.flags = wantFlags
            runCatching { wm.updateViewLayout(r, p) }
        }
        // 穿透样式的 ✕ 是独立小窗，同样会在隐身期挡住应用内的点击
        val cp = closeParams
        if (cp != null && closeAdded) {
            val wantCloseFlags = if (AppGate.visible) {
                cp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            } else {
                cp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            }
            if (cp.flags != wantCloseFlags) {
                cp.flags = wantCloseFlags
                closeHandle?.let { runCatching { wm.updateViewLayout(it, cp) } }
            }
        }
    }

    private fun startTicker() {
        stopTicker()
        gateTick = 0
        scheduleNextFrame()
    }

    /** 闸门检查计数器：隐藏态每 5 个 500ms tick（约 2.5s）核一次即可。 */
    private var gateTick = 0

    /** 单次刷新：隐藏态只低频核闸门，可见态按精度刷新内容。 [now] 由帧回调按 vsync 时刻传入。 */
    private fun tickOnce(now: Long = com.preciseclock.lh.time.Clock.now) {
        gateTick++
        val hidden = AppGate.visible
        if (hidden && gateTick % 5 == 0) syncGate(rebuild = false)
        if (!hidden) updateContent(now)
    }

    /**
     * 安排下一拍：毫秒模式跟随 vsync，其余模式按到整秒边界 / 隐藏检查间隔用 handler 休眠。
     * 每拍结束后重新判定，模式切换无需额外重建 ticker。
     */
    private fun scheduleNextFrame() {
        if (AppGate.visible) {
            handler.postDelayed(handlerTick, HIDDEN_TICK_MS)
            return
        }
        if (needsMillisecondTick()) {
            if (!framePosted) {
                framePosted = true
                Choreographer.getInstance().postFrameCallback(frameCallback)
            }
            return
        }
        // 整秒模式：只在对的那一帧更新，其余时间休眠到下一个秒边界，不逐帧空转。
        handler.postDelayed(handlerTick, tickDelayMs())
    }

    /** 毫秒模式已改走 Choreographer；此函数只在整秒模式计算到下一秒的延迟。 */
    private fun tickDelayMs(): Long =
        SyncSupport.msUntilNextSecond(Clock.now).coerceIn(16L, 1000L)

    /** 刷新频率变了就重置节拍（毫秒↔整秒），让下一拍按新模式调度。 */
    private fun restartTickerIfNeeded() {
        val wasMs = lastTickMillis
        val nowMs = needsMillisecondTick()
        if (wasMs == nowMs) return
        lastTickMillis = nowMs
        startTicker()
    }

    private fun stopTicker() {
        handler.removeCallbacks(handlerTick)
        if (framePosted) {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            framePosted = false
        }
    }

    // ---------------- 触摸 ----------------

    private fun onTouch(ev: MotionEvent): Boolean {
        if (shatterClosing) return true   // 2：退场动画期间屏蔽触摸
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
                if (!dragged && (abs(dx) > slop || abs(dy) > slop)) {
                    dragged = true
                    // 真正开始拖动才弹出删除按钮；单纯点击不会出现
                    // 穿透模式收不到触摸，这里再守一道
                    if ((prefs.dragToDelete || moveUnlockUntilElapsed > SystemClock.elapsedRealtime()) &&
                        !prefs.pierceMode
                    ) showDeleteTarget()
                }
                // 通知栏「移动位置」触发后临时解除锁定，解锁窗口内可拖动。
                val moveUnlocked =
                    moveUnlockUntilElapsed > SystemClock.elapsedRealtime()
                val deleteEnabled = (prefs.dragToDelete || moveUnlocked) && !prefs.pierceMode
                // 开了「拖到底部删除」后，即使锁定了也允许拖动（拖到 × 松手即删），
                // 否则锁定时根本没法把胶囊拖到删除目标。若松手时没落在删除目标，UP 里会回弹。
                val canDrag = !prefs.lockPosition || moveUnlocked || deleteEnabled
                if (dragged && canDrag) {
                    // 合帧：用临时坐标算 clamp，下一帧只做一次 updateViewLayout。
                    val tmp = WindowManager.LayoutParams().apply {
                        x = startX + dx.toInt()
                        y = startY + dy.toInt()
                    }
                    clampPosition(tmp, v)
                    dragTargetX = tmp.x
                    dragTargetY = tmp.y
                    if (!dragPending) {
                        dragPending = true
                        Choreographer.getInstance().postFrameCallback(dragFrameCallback)
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                // 合帧尚有未落地的目标坐标时立即同步，保证松手判定用的是最终位置。
                if (dragPending) {
                    Choreographer.getInstance().removeFrameCallback(dragFrameCallback)
                    dragFrameCallback.doFrame(SystemClock.elapsedRealtime())
                }
                val moveUnlockedNow = moveUnlockUntilElapsed > SystemClock.elapsedRealtime()
                val deleteEnabled = (prefs.dragToDelete || moveUnlockedNow) && !prefs.pierceMode
                val drop = ev.action == MotionEvent.ACTION_UP && dragged &&
                    deleteEnabled && droppedOnDeleteTarget(p, v)
                if (drop) {
                    // 落入删除：悬浮窗碎成轮廓色光屑向四周发散，✕ 同步收尾，结束再收窗。
                    animateShatterThenClose(onEnd = { closeWindowOnly() })
                    return true
                }
                // 没落进删除目标：恢复本体缩放/透明度并撤掉删除按钮
                v.scaleX = 1f; v.scaleY = 1f; v.alpha = 1f
                hideDeleteTarget()
                // 6：锁定态未落入删除目标时，用轻微过冲的弹簧动画平滑弹回原位。
                if (dragged && prefs.lockPosition && !moveUnlockedNow && !drop) {
                    val fromX = p.x
                    val fromY = p.y
                    reboundAnim?.cancel()
                    android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = 220L
                        interpolator = android.view.animation.OvershootInterpolator(0.8f)
                        addUpdateListener { anim ->
                            val t = anim.animatedValue as Float
                            val np = params ?: return@addUpdateListener
                            np.x = (fromX + (startX - fromX) * t).toInt()
                            np.y = (fromY + (startY - fromY) * t).toInt()
                            runCatching { wm.updateViewLayout(v, np) }
                            syncCloseHandlePosition()
                        }
                        addListener(object : android.animation.Animator.AnimatorListener {
                            override fun onAnimationCancel(a: android.animation.Animator) { reboundAnim = null }
                            override fun onAnimationStart(a: android.animation.Animator) {}
                            override fun onAnimationEnd(a: android.animation.Animator) { reboundAnim = null }
                            override fun onAnimationRepeat(a: android.animation.Animator) {}
                        })
                        reboundAnim = this
                        start()
                    }
                }
                if (!dragged) {
                    // 抬手未拖动算一次点击：先走 performClick，无障碍服务才能把这次点击识别成 click 动作
                    v.performClick()
                    if (prefs.haptic) {
                        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                    if (prefs.clickToApp) {
                        openApp()
                    }
                } else if (prefs.rememberPosition) {
                    // 只有开了「记忆位置」才把手动拖到的坐标落盘；关掉后拖动不持久化，重启回默认点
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

    /** 把窗口坐标限制在屏幕可视范围内，避免整颗胶囊被拖出屏幕后回不来。
     *  辉光边距 pad 内允许探到屏幕外：胶囊本体贴边时，外圈光晕自然延伸到屏外被裁掉。 */
    private fun clampPosition(p: WindowManager.LayoutParams, v: View) {
        val vw = v.width
        val vh = v.height
        if (vw <= 0 || vh <= 0) return
        val pad = (root as? ContentSizedFrame)?.padPx ?: 0
        val sw = resources.displayMetrics.widthPixels
        val sh = resources.displayMetrics.heightPixels
        p.x = p.x.coerceIn(-pad, (sw - vw + pad).coerceAtLeast(0))
        p.y = p.y.coerceIn(-pad, (sh - vh + pad).coerceAtLeast(0))
    }

    private fun openApp() {
        try {
            val i = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            startActivity(i)
        } catch (e: Exception) {
            com.preciseclock.lh.CrashReporter.note(this@OverlayService, "overlay/open-app", e)
        }
    }

    // ---------------- 通知 ----------------

    // minSdk 26，通知通道恒可用，这里不再做 SDK 判断
    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(
            CHANNEL_ID,
            ui().getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        ch.description = ui().getString(R.string.channel_desc)
        ch.setShowBadge(false)
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(ui().getString(R.string.overlay_notify_title_window))
            .setContentText(ui().getString(R.string.overlay_notify_text))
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
                    ui().getString(R.string.overlay_action_sync),
                    PendingIntent.getService(
                        this,
                        3,
                        Intent(this, OverlayService::class.java).setAction(ACTION_SYNC),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    null,
                    ui().getString(R.string.overlay_action_close),
                    PendingIntent.getService(
                        this,
                        2,
                        Intent(this, OverlayService::class.java).setAction(ACTION_HIDE),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                ).build()
            )
            // 通知栏里也能重新摆位置：临时解锁拖动，不用回应用里拖
            .addAction(
                Notification.Action.Builder(
                    null,
                    ui().getString(R.string.overlay_action_move),
                    PendingIntent.getService(
                        this,
                        4,
                        Intent(this, OverlayService::class.java).setAction(ACTION_MOVE),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                ).build()
            )
            .build()

    // ---------------- 生命周期 ----------------

    /** 2：旋转/分屏时重定位删除圆与判定矩形，避免拖动中坐标失效。 */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (deleteTarget != null) placeDeleteTarget()
        applyStyle()
        syncGate(rebuild = false)
    }

    override fun onDestroy() {
        RuntimeState.overlayServiceAlive = false
        RuntimeState.overlayVisible = false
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
 * 超级岛由自己的常驻前台服务维护，切前后台不再停起。
 * 由 MainActivity 的 onStart / onStop 维护，两个服务都读它。
 */
object AppGate {
    @Volatile
    var visible: Boolean = false
}

object OverlayController {

    /** 所有悬浮窗触发的校时共享一个生命周期；新请求取消旧请求，避免网络任务堆积。 */
    private val syncScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
    )
    @Volatile
    private var syncJob: kotlinx.coroutines.Job? = null

    /** 上次「开悬浮窗触发校时」的单调时刻，30 秒内重复开关不重复校时。 */
    private var lastOverlaySyncElapsed = 0L

    /**
     * 打开悬浮窗时校时：先快速采 1 次立即生效，再在后台做 5 次精修。
     * 「打开即抢」场景下，让用户最快看到刚校过的时间，同时保留多次采样的稳定性。
     */
    private fun syncOnOverlayShown(ctx: Context) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastOverlaySyncElapsed < 30_000L) return
        lastOverlaySyncElapsed = now
        syncJob?.cancel()
        syncJob = syncScope.launch {
            val prefs = Prefs.get(ctx.applicationContext)
            val endpoint = com.preciseclock.lh.time.Sources.byId(prefs.sourceId)
            // 快速首发：一次采样拿到就用；失败也不阻断后台精修
            runCatching { com.preciseclock.lh.time.Clock.quickSync(endpoint) }
            // 后台精修：完整采样；新的同步请求会取消本任务
            runCatching { com.preciseclock.lh.time.Clock.sync(endpoint) }
        }
    }
    /**
     * 立即校时（长按悬浮窗 / 通知栏按钮）。
     *
     * 与 [syncOnOverlayShown] 的区别：不走 30 秒节流——用户主动要求的校准必须马上执行，
     * 否则刚校完又长按一次会毫无反应。仍然走 Clock 内部的同步锁，与自动同步串行，不会互相覆盖。
     */
    fun syncNow(ctx: Context) {
        syncJob?.cancel()
        syncJob = syncScope.launch {
            runCatching {
                val app = ctx.applicationContext
                val prefs = Prefs.get(app)
                val endpoint = com.preciseclock.lh.time.Sources.byId(prefs.sourceId)
                // 快速首发让显示立刻更新，再后台完整精修
                runCatching { com.preciseclock.lh.time.Clock.quickSync(endpoint) }
                runCatching { com.preciseclock.lh.time.Clock.sync(endpoint) }
            }
        }
    }

    /**
     * 总开关在首页。悬浮窗与超级岛互相独立：
     * - 悬浮窗：总开关 + 「悬浮窗」开关
     * - 超级岛：总开关 + 「超级岛」开关；服务只要在跑就一直挂着通知，不再按前后台反复停起
     */
    fun apply(ctx: Context, reposition: Boolean = false) {
        val prefs = Prefs.get(ctx.applicationContext)
        val master = prefs.overlayOn
        val wantOverlay = master && prefs.overlayWindow && !prefs.overlayWindowDismissed &&
            android.provider.Settings.canDrawOverlays(ctx)
        val wantIsland = master && prefs.islandOn

        if (wantOverlay) {
            // 打开即校时：快速首发 + 后台精修，30 秒内不重复
            syncOnOverlayShown(ctx)
            // 先让已存活的实例立刻跟上前台/后台状态，再发启动意图。
            // 以前只依赖 start 之后的回调，后台被限制启动服务时就会白等一两秒才出现。
            OverlayService.syncGateNow()
            runCatching { OverlayService.start(ctx, reposition) }
            OverlayService.syncGateNow()
            // 补一次：切前后台那一瞬窗口可能还没走完 attach，400ms 后再核一遍，
            // 掉挂载就重建，避免胶囊拖到下一轮 tick 才出现。
            Handler(Looper.getMainLooper()).postDelayed({
                runCatching { OverlayService.syncGateNow() }
            }, 400L)
        } else {
            OverlayService.detachNow()
            OverlayService.stop(ctx)
        }
        if (wantIsland) {
            // 对照 Live Clock：不设「应用可见才启动」的闸门。之前用 AppGate.visible 挡住，
            // 手势退出/点 Fab 退出后 visible=false，岛服务永远起不来，普通时间岛也跟着不显示。
            // IslandService.onCreate 第一时间 startForeground(minimal())，后台 startForegroundService 也是安全的。
            // 用真实运行状态判断，不用 alive 静态布尔：通知被系统清掉后 alive 可能残留 true。
            if (!IslandService.isRunning(ctx)) {
                runCatching { IslandService.start(ctx) }
                    .onFailure { com.preciseclock.lh.CrashReporter.note(ctx, "island/start", it) }
            } else {
                // 服务在跑但通知可能被清掉或内容过期，强制重推一次。
                IslandService.refreshGate()
            }
        } else {
            // 没跑就别 stopService：对一个「刚被请求拉起、还没真正 onCreate」的服务发停止，
            // 会和系统的前台服务超时检查撞在一起，白白多出一条崩溃路径。
            if (IslandService.alive) IslandService.stop(ctx)
        }
        // 开关变化后主动让磁贴重新取状态：面板展开期间外部改状态也能即时反映，
        // 不必等下次下拉触发 onStartListening。
        runCatching {
            android.service.quicksettings.TileService.requestListeningState(
                ctx,
                android.content.ComponentName(ctx, ClockTileService::class.java)
            )
        }
    }

    fun show(ctx: Context) {
        val prefs = Prefs.get(ctx.applicationContext)
        prefs.overlayOn = true
        prefs.overlayWindowDismissed = false
        apply(ctx)
    }

    fun hide(ctx: Context) {
        val prefs = Prefs.get(ctx.applicationContext)
        prefs.overlayOn = false
        prefs.overlayWindowDismissed = false
        OverlayService.detachNow()
        OverlayService.stop(ctx)
        if (IslandService.alive) IslandService.stop(ctx)
    }
}

/**
 * 尺寸由内容层（第一个子视图）决定，并在四周预留 [padPx] 边距：窗口表面把这圈边距也算进去，
 * 流光/辉光层在边距内绘制，不会被窗口表面在端部裁出平口。普通 FrameLayout 在 wrap 内容模式下，
 * MATCH_PARENT 子视图会按父级 AT_MOST 规格量到整屏，反过来把窗口撑成近全屏大卡片；
 * 这里先量内容层定尺寸，再按内容 + 边距测量两层。
 */
private class ContentSizedFrame(ctx: Context, var padPx: Int) : FrameLayout(ctx) {

    /** 布局预览等工具需要一个 (Context) 构造，运行时只用上面那个带边距的版本 */
    constructor(ctx: Context) : this(ctx, 0)

    init {
        clipChildren = false
        clipToPadding = false
    }

    fun setPad(px: Int) {
        val p = px.coerceAtLeast(0)
        if (p == padPx) return
        padPx = p
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val content = getChildAt(0)
        if (content == null) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        measureChild(content, widthMeasureSpec, heightMeasureSpec)
        val cw = content.measuredWidth
        val ch = content.measuredHeight
        val pad = padPx
        setMeasuredDimension(cw + 2 * pad, ch + 2 * pad)

        val flow = getChildAt(1)
        if (flow != null) {
            flow.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(cw + 2 * pad, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(ch + 2 * pad, android.view.View.MeasureSpec.EXACTLY)
            )
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val content = getChildAt(0) ?: return
        val cw = content.measuredWidth
        val ch = content.measuredHeight
        val pad = padPx
        content.layout(pad, pad, pad + cw, pad + ch)
        val flow = getChildAt(1) ?: return
        flow.layout(0, 0, cw + 2 * pad, ch + 2 * pad)
    }
}

/**
 * 悬浮窗拖入删除时的碎片发散层：全屏透明 View，onDraw 按进度 t(0..1) 绘制
 * 悬浮窗轮廓色为主的细碎光屑，向外炸开、旋转、缩小淡出。
 */
@android.annotation.SuppressLint("ViewConstructor")
private class ShatterView(
    ctx: android.content.Context,
    private val shards: List<Shard>,
) : View(ctx) {

    data class Shard(
        val x0: Float, val y0: Float,
        val vx: Float, val vy: Float,
        val rot0: Float, val vRot: Float,
        val size: Float,
        val color: Int,
        val life: Float,      // 相对生命周期 0..1，内圈短、外圈长
        val streak: Boolean,  // 细长径向光条
    )

    var progress: Float = 0f
        set(value) { field = value; invalidate() }
    /** 1：起势弹入 0..1，控制碎片从圆周内侧 0.6× 弹到 1× 并快速拉满亮度。 */
    var burst: Float = 1f
        set(value) { field = value; invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    override fun onDraw(canvas: Canvas) {
        val t = progress.coerceIn(0f, 1f)
        val b = burst.coerceIn(0f, 1f)
        val cx = width / 2f
        val cy = height / 2f
        for (s in shards) {
            val st = (t / s.life).coerceIn(0f, 1.2f)
            if (st >= 1f) continue
            // 1：起势半径从 0.6× 弹到 1×；外扩位置按 t 走。
            val bx = cx + (s.x0 - cx) * (0.6f + 0.4f * b)
            val by = cy + (s.y0 - cy) * (0.6f + 0.4f * b)
            val x = bx + s.vx * t
            val y = by + s.vy * t
            val size = s.size * (1f - 0.45f * st)
            // 3：内圈 fade 更快，外圈更缓；1：起势阶段亮度快速拉满。
            val fade = (1f - st * st * st).coerceIn(0f, 1f) * (0.35f + 0.65f * b)
            val baseAlpha = Color.alpha(s.color).coerceAtLeast(225)
            val a = (baseAlpha * fade).toInt().coerceIn(0, 255)
            if (a <= 0) continue
            paint.color = Color.argb(a, Color.red(s.color), Color.green(s.color), Color.blue(s.color))
            canvas.withTranslation(x, y) {
                // 5：每 3 片加一层同色低透明辉光，观感接近但绘制开销降 2/3。
                if (s.streak || s.life > 0.95f) {
                    val rg = size * 1.4f
                    paint.color = Color.argb((a * 0.22f).toInt(), Color.red(s.color), Color.green(s.color), Color.blue(s.color))
                    drawCircle(0f, 0f, rg, paint)
                }
                paint.color = Color.argb(a, Color.red(s.color), Color.green(s.color), Color.blue(s.color))
                rotate(s.rot0 + s.vRot * t)
                if (s.streak) {
                    // 5：细长径向光条，长边沿径向。
                    val halfW = size * 0.22f
                    val halfH = size * 1.6f
                    drawRoundRect(-halfW, -halfH, halfW, halfH, halfW, halfW, paint)
                } else {
                    val half = size / 2f
                    drawRoundRect(-half, -half, half, half, half * 0.35f, half * 0.35f, paint)
                }
            }
        }
    }
}

/**
 * 删除目标圆：自定义 View 在 Canvas 里直接画圆，窗口给足余量，圆半径按动画直接算，
 * 不依赖 View.scale / updateViewLayout，彻底避免放大时被窗口边界裁剪。
 */
@android.annotation.SuppressLint("ViewConstructor")
private class DeleteTargetView(
    ctx: android.content.Context,
    private val baseRadiusPx: Float,
    private val dp: Float,
) : View(ctx) {

    var progress: Float = 0f
        set(value) { field = value; invalidate() }
    var appear: Float = 0f
        set(value) { field = value; invalidate() }
    var exitScale: Float = 1f
        set(value) { field = value; invalidate() }
    var exitAlpha: Float = 1f
        set(value) { field = value; invalidate() }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }

    /** 当前视觉半径，供落点判定与碎片圆周使用。 */
    fun visualRadius(): Float = baseRadiusPx * (1f + 0.35f * progress) * appear * exitScale

    private fun mixArgb(from: Int, to: Int, t: Float): Int = Color.argb(
        (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t).toInt(),
        (Color.red(from) + (Color.red(to) - Color.red(from)) * t).toInt(),
        (Color.green(from) + (Color.green(to) - Color.green(from)) * t).toInt(),
        (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t).toInt(),
    )

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = visualRadius()
        if (r <= 0f) return
        val p = progress.coerceIn(0f, 1f)
        val ea = exitAlpha.coerceIn(0f, 1f)
        fillPaint.color = mixArgb(0x99000000.toInt(), 0xFFD32F2F.toInt(), p).let {
            Color.argb((Color.alpha(it) * ea).toInt(), Color.red(it), Color.green(it), Color.blue(it))
        }
        strokePaint.color = mixArgb(0x66FFFFFF.toInt(), 0xAAFFFFFF.toInt(), p).let {
            Color.argb((Color.alpha(it) * ea).toInt(), Color.red(it), Color.green(it), Color.blue(it))
        }
        strokePaint.strokeWidth = (1.5f + 0.5f * p) * dp
        canvas.drawCircle(cx, cy, r - strokePaint.strokeWidth / 2f, fillPaint)
        canvas.drawCircle(cx, cy, r - strokePaint.strokeWidth / 2f, strokePaint)
        textPaint.color = Color.argb((255 * ea).toInt(), 255, 255, 255)
        textPaint.textSize = (22f + 2f * p) * dp * appear * exitScale
        val fm = textPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText("✕", cx, baseline, textPaint)
    }
}
