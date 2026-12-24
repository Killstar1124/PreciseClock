package com.preciseclock.lh.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.core.content.edit

/**
 * 统一配置中心：SharedPreferences 持久化 + Compose 状态驱动界面刷新。
 *
 * 关键设计：SharedPreferences 本身不是 Compose 状态，读取它不会让界面重组。
 * 所以这里维护一个 Compose 可观察的 [tick]：
 *  - 每个读取函数都先读一次 tick，任何读过配置的组合都因此订阅了配置变化；
 *  - 每个写入函数写完后 tick+1，读过该配置的界面立即重组。
 * 同时 [revision] 这个 Flow 继续给后台服务（自动同步、悬浮窗）用。
 */
class Prefs private constructor(ctx: Context) {

    private val appCtx: Context = ctx.applicationContext

    private val sp: SharedPreferences =
        ctx.applicationContext.getSharedPreferences("precise_clock", Context.MODE_PRIVATE)

    /** 只在内存里的读缓存：保证读写立刻一致，不受磁盘异步影响 */
    private val cache = HashMap<String, Any?>()

    private val tick = mutableIntStateOf(0)

    /** 悬浮窗权限状态：Compose 浮钮用 present 状态订阅，Activity 的 onStart 可跨生命周期更新。 */
    val overlayPermittedPresent = mutableStateOf(false)

    private val _revision = MutableStateFlow(0L)
    val revision: MutableStateFlow<Long> = _revision

    /** 最近一次 import 是否完整成功；UI 据此提示，避免写了半截却报"导入成功"。 */
    @Volatile
    var lastImportOk: Boolean = true
        private set

    fun bump() {
        tick.intValue = tick.intValue + 1
        _revision.value = _revision.value + 1
    }

    /** 读取一次 tick，使当前组合订阅配置变化 */
    private fun <T> tracked(value: () -> T): T {
        tick.intValue
        return value()
    }

    private fun <T : Any> put(k: String, v: T) {
        // 值没变就不要写盘、也不要触发重组（拖动滑块时大量重复回调会走到这里）
        if (cache[k] == v) return
        cache[k] = v
        sp.edit {
            when (v) {
                is String -> putString(k, v)
                is Int -> putInt(k, v)
                is Boolean -> putBoolean(k, v)
                is Float -> putFloat(k, v)
                else -> putString(k, v.toString())
            }
        }
        bump()
    }

    private fun s(k: String, d: String): String = tracked {
        @Suppress("UNCHECKED_CAST")
        (cache[k] as? String) ?: sp.getString(k, d) ?: d
    }

    private fun i(k: String, d: Int): Int = tracked {
        (cache[k] as? Int) ?: sp.getInt(k, d)
    }

    private fun b(k: String, d: Boolean): Boolean = tracked {
        (cache[k] as? Boolean) ?: sp.getBoolean(k, d)
    }

    private fun f(k: String, d: Float): Float = tracked {
        (cache[k] as? Float) ?: sp.getFloat(k, d)
    }

    init {
        migrateSplitToggles()
        overlayPermittedPresent.value = android.provider.Settings.canDrawOverlays(appCtx)
    }

    /**
     * 1.19 起「展示目标」拆成「悬浮窗 / 超级岛」两个独立开关。
     * 老配置里的 display_mode 在第一次启动时翻译成这两个开关，之后不再读写它。
     */
    private fun migrateSplitToggles() {
        if (sp.getBoolean("split_toggles_migrated", false)) return
        val mode = sp.getString("display_mode", "overlay") ?: "overlay"
        cache["overlay_window"] = mode != "island"
        cache["island_on"] = mode == "island" || mode == "both"
        sp.edit {
            putBoolean("overlay_window", mode != "island")
            putBoolean("island_on", mode == "island" || mode == "both")
            putBoolean("split_toggles_migrated", true)
        }
    }

    // ---------- 外观 ----------
    /**
     * 界面风格：miuix（默认，HyperOS 风格）/ material（Material 3，Monet 动态色，与 KSU 一致）。
     * 两套界面并存，设置里随时切换，不触碰任何业务配置。
     */
    var uiStyle: String
        get() = s("ui_style", "miuix")
        set(v) = put("ui_style", v)

    /** AMOLED 纯黑背景；对齐 KSU 的「纯黑背景」。 */
    var amoled: Boolean
        get() = b("amoled", false)
        set(v) = put("amoled", v)

    /** 强调色种子（ARGB，0 = 跟随壁纸）；对齐 KSU Monet 的「强调色」。 */
    var accentSeed: Int
        get() = i("accent_seed", 0)
        set(v) = put("accent_seed", v)

    /** 色彩主题（色彩标准）：2021 / 2025；对齐 KSU 的「色彩主题」。 */
    var colorSpec: String
        get() = s("color_spec", "2025")
        set(v) = put("color_spec", v)

    /** 色彩风格：tonalSpot / vibrant / expressive / neutral 等；对齐 KSU 的「色彩风格」。 */
    var paletteStyle: String
        get() = s("palette_style", "tonalSpot")
        set(v) = put("palette_style", v)

    /** system / light / dark */
    var themeMode: String
        get() = s("theme_mode", "system")
        set(v) = put("theme_mode", v)

    /** 应用内语言："" 跟随系统 / "zh" / "en" */
    var appLang: String
        get() = s("app_lang", "")
        set(v) = put("app_lang", v)

    /** 是否使用取色（Monet） */
    var monet: Boolean
        get() = b("monet", false)
        set(v) = put("monet", v)

    /** 预测返回手势：对齐 KSU 的 enablePredictiveBack，靠系统 OnBackInvokedCallback 实现。 */
    var enablePredictiveBack: Boolean
        get() = b("enable_predictive_back", true)
        set(v) = put("enable_predictive_back", v)

    /** 横移返回手势：对齐 KSU 的 enableSwipeDismiss，决定 NavDisplay entry 的 swipeDismiss 方向。 */
    var enableSwipeDismiss: Boolean
        get() = b("enable_swipe_dismiss", true)
        set(v) = put("enable_swipe_dismiss", v)

    /** 页面切换手势：0 = Native（Pager 自己处理横滑），1 = CrossAxis（Pager 不拦截，交给子页面）。对齐 KSU pagerInterceptionMode。 */
    var pagerInterceptionMode: Int
        get() = i("pager_interception_mode", 1).coerceIn(0, 1)
        set(v) = put("pager_interception_mode", v.coerceIn(0, 1))

    /**
     * 界面缩放：1.0 表示完全跟随系统（默认）。
     * 对齐上游 KSU 主题页的无极调节，连续范围 80%–110%，松手/拖动即时生效。
     */
    var uiScale: Float
        get() = f("ui_scale", 1.0f)
        set(v) = put("ui_scale", v.coerceIn(0.8f, 1.1f))

    /** 底栏样式：false（默认）= OS4 贴底导航栏；true = iOS 悬浮胶囊底栏。 */
    var floatingBar: Boolean
        get() = b("floating_bar", false)
        set(v) = put("floating_bar", v)

    // ---------- 首页启动浮钮 ----------
    /** 是否显示首页右下角的启动浮钮（关掉后仍可在「显示」页控制悬浮窗） */
    var fabEnabled: Boolean
        get() = b("fab_enabled", true)
        set(v) = put("fab_enabled", v)

    /** 是否显示首页的古诗词卡片（开关在「设置 → 诗词」） */
    var showHomePoetry: Boolean
        get() = b("show_home_poetry", true)
        set(v) = put("show_home_poetry", v)

    /** 一言来源：online（联网，地址由 poetryApi 决定）/ local（本地内置） */
    var poetrySource: String
        get() = s("poetry_source", "online").let {
            // 兼容旧值：以前联网统一叫 jinrishici，现统一为 online。
            if (it == "jinrishici") "online" else it
        }
        set(v) = put("poetry_source", v)

    /** 今日诗词 API 地址（可自定义） */
    var poetryApi: String
        get() = s("poetry_api", "https://v2.jinrishici.com/one.json")
        set(v) = put("poetry_api", v)

    /** 是否显示诗词出处（朝代 · 作者 · 标题） */
    var poetryShowOrigin: Boolean
        get() = b("poetry_show_origin", true)
        set(v) = put("poetry_show_origin", v)

    /** 浮钮直径，44–72dp，默认 56dp */
    var fabSize: Int
        get() = i("fab_size", 56)
        set(v) = put("fab_size", v.coerceIn(44, 72))

    /** 浮钮距屏幕右边缘的距离，12–64dp，默认 40dp */
    var fabMarginEnd: Int
        get() = i("fab_margin_end", 40)
        set(v) = put("fab_margin_end", v.coerceIn(12, 64))

    /** 浮钮圆角半径（占边长百分比 0–50）；50 为正圆，0 为直角方形 */
    var fabCorner: Int
        get() = i("fab_corner", 50).coerceIn(0, 50)
        set(v) = put("fab_corner", v.coerceIn(0, 50))

    /** 浮钮横向拉伸量（单侧额外内边距 0–48dp）：0 为等宽方形，越大越接近扁长胶囊 */
    var fabPad: Int
        get() = i("fab_pad", 0).coerceIn(0, 48)
        set(v) = put("fab_pad", v.coerceIn(0, 48))

    /** 浮钮图标相对默认尺寸的比例（30–70，默认 46） */
    var fabIconScale: Int
        get() = i("fab_icon_scale", 46).coerceIn(30, 70)
        set(v) = put("fab_icon_scale", v.coerceIn(30, 70))

    /** 浮钮图标：playstop 播放/停止（随状态切换）/ clock 时钟 / dot 纯圆点 */
    var fabIcon: String
        get() = s("fab_icon", "playstop").takeIf { it in setOf("playstop", "clock", "dot") } ?: "playstop"
        set(v) = put("fab_icon", v.takeIf { it in setOf("playstop", "clock", "dot") } ?: "playstop")

    /** 浮钮图标颜色：theme 跟随主题色 / white 白色 / ink 深墨色 */
    var fabTint: String
        get() = s("fab_tint", "theme").takeIf { it in setOf("theme", "white", "ink") } ?: "theme"
        set(v) = put("fab_tint", v.takeIf { it in setOf("theme", "white", "ink") } ?: "theme")

    /** 浮钮不透明度，40–100（%），默认 100 */
    var fabOpacity: Int
        get() = i("fab_opacity", 100)
        set(v) = put("fab_opacity", v.coerceIn(40, 100))

    /** 浮钮是否走液态玻璃折射（关掉就是实色圆底，省电也更实心） */
    var fabGlass: Boolean
        get() = b("fab_glass", true)
        set(v) = put("fab_glass", v)

    // ---------- 超级岛通知样式 ----------
    /**
     * 超级岛实现方式：native = MIUI 原生焦点通知（走 requestPromotedOngoing）；
     * hyperisland = HyperIsland 接管（用它的 shortCriticalText 岛渲染）。
     */
    var islandMode: String
        get() = s("island_mode", "native").takeIf { it in setOf("native", "hyperisland") } ?: "native"
        set(v) = put("island_mode", v.takeIf { it in setOf("native", "hyperisland") } ?: "native")

    /** 岛上图标：clock / calendar / globe / custom */
    var islandIcon: String
        get() = s("island_icon", "clock")
        set(v) = put("island_icon", v)

    /** 自定义图标：复制到应用私有目录后的绝对路径 */
    var islandIconPath: String
        get() = s("island_icon_path", "")
        set(v) = put("island_icon_path", v)

    /** 岛图标大小（12–28，默认 22）：换算成图标在固定槽位里的填充比例，真机与预览同步 */
    var islandIconSize: Int
        get() = i("island_icon_size", 22).coerceIn(12, 28)
        set(v) = put("island_icon_size", v.coerceIn(12, 28))

    /** 自定义通知内容开关 */
    var islandContentOn: Boolean
        get() = b("island_content_on", false)
        set(v) = put("island_content_on", v)

    /** 岛左侧的自定义文字（图标旁边那句） */
    var islandLeftText: String
        get() = s("island_left_text", "")
        set(v) = put("island_left_text", v)

    /** 岛右侧的时间格式串（如 HH:mm:ss），留空显示 Live Clock */
    var islandRightPattern: String
        get() = s("island_right_pattern", "")
        set(v) = put("island_right_pattern", v)

    /** 模糊效果总开关 */
    var blurEnabled: Boolean
        get() = b("blur_enabled", true)
        set(v) = put("blur_enabled", v)

    /** 模糊强度（dp），与备份导入同一区间，避免导出/导入值不一致。 */
    var blurRadius: Int
        get() = i("blur_radius", 12).coerceIn(0, 30)
        set(v) = put("blur_radius", v.coerceIn(0, 30))

    /** 预测返回手势中页面的最大横移距离（屏幕宽度百分比） */
    var backDistance: Int
        get() = i("back_distance", 50)
        set(v) = put("back_distance", v)

    /** 背景样式：theme / gray / dark / gradient */
    var wallpaper: String
        get() = s("wallpaper", "theme")
        set(v) = put("wallpaper", v)

    /**
     * 悬浮窗：独立开关。总开关（[overlayOn]）打开后才有效。
     * 和超级岛互不影响，可以只开一个，也可以两个都开。
     */
    var overlayWindow: Boolean
        get() = b("overlay_window", true)
        set(v) = put("overlay_window", v)

    /**
     * 超级岛：独立开关。
     * 开启后由一个常驻前台通知维护状态栏胶囊，前提是总开关也开着。
     */
    var islandOn: Boolean
        get() = b("island_on", false)
        set(v) = put("island_on", v)

    /** 到点提醒：当前倒计时事件到期时发通知 + 震动 + 默认提示音 */
    var eventRemind: Boolean
        get() = b("event_remind", true)
        set(v) = put("event_remind", v)

    /**
     * 13+ 的通知权限是否已经主动请求过一次。
     * 系统在被拒两次后不再弹系统对话框，而是一直请求又会显得很烦，所以只主动问一次，
     * 之后交给事件页的横幅（可反复点进系统设置）。
     */
    var notifAsked: Boolean
        get() = b("notif_asked", false)
        set(v) = put("notif_asked", v)

    /**
     * 已废弃：旧版「原生上岛（focus.param）」开关。超级岛现在统一走推广常驻通知，
     * 该键只保留下来兼容老备份的导入/导出，界面与服务都不再读取。
     */
    @Deprecated("保留仅为备份兼容，不再参与运行逻辑")
    var nativeIsland: Boolean
        get() = b("native_island", true)
        set(v) = put("native_island", v)

    /** 悬浮窗样式：pill 透明穿透胶囊 / glass 深色玻璃胶囊 / dot 点阵数字 */
    var overlayStyle: String
        get() = s("overlay_style", "glass").takeIf { it in setOf("pill", "glass", "dot") } ?: "glass"
        set(v) = put("overlay_style", v.takeIf { it in setOf("pill", "glass", "dot") } ?: "glass")

    // ---------- 时间源 ----------
    var sourceId: String
        get() = s("source_id", "taobao")
        set(v) = put("source_id", v)

    var rememberSource: Boolean
        get() = b("remember_source", true)
        set(v) = put("remember_source", v)

    var autoIntervalSec: Int
        get() = i("auto_interval", 60)
        set(v) = put("auto_interval", v)

    /**
     * 首页「自动同步」开关关闭前的最后一个非零间隔。
     * 开关是布尔量而设置页的间隔是档位（含 0=关闭），关掉时把当前间隔存这里，
     * 再打开时原样恢复，避免一开一关就被重置成默认 60 秒（痛点 16）。
     */
    var autoIntervalLastSec: Int
        get() = i("auto_interval_last", 60).coerceAtLeast(1)
        set(v) = put("auto_interval_last", v.coerceAtLeast(1))

    // ---------- 悬浮窗外观 ----------
    var overlayOn: Boolean
        get() = b("overlay_on", false)
        set(v) = put("overlay_on", v)

    /** 悬浮窗视图被悬浮窗自身的关闭按钮临时收起；不改变「是否启用悬浮窗功能」设置。 */
    var overlayWindowDismissed: Boolean
        get() = b("overlay_window_dismissed", false)
        set(v) = put("overlay_window_dismissed", v)

    var fontSize: Int
        get() = i("font_size", 22)
        set(v) = put("font_size", v.coerceIn(12, 40))

    /** Shared font family and weight used by both the home clock and overlay. */
    var clockFont: String
        get() = s("clock_font", "system").takeIf { it in setOf("system", "sans", "serif", "mono", "custom") } ?: "system"
        set(v) = put("clock_font", v.takeIf { it in setOf("system", "sans", "serif", "mono", "custom") } ?: "system")

    var customFontFile: String
        get() = s("custom_font_file", "")
        set(v) = put("custom_font_file", v.takeIf { it.matches(Regex("[A-Za-z0-9._-]{1,120}")) } ?: "")

    var clockWeight: String
        get() = s("clock_weight", "normal").takeIf { it in setOf("normal", "medium", "bold") } ?: "normal"
        set(v) = put("clock_weight", v.takeIf { it in setOf("normal", "medium", "bold") } ?: "normal")

    var bgColor: Int
        get() = i("bg_color", 0xCC1F1F1F.toInt())
        set(v) = put("bg_color", v)

    var textColor: Int
        get() = i("text_color", 0xFFFFFFFF.toInt())
        set(v) = put("text_color", v)

    /** 毫秒段（小数点后三位）单独着色；默认蓝色高亮。 */
    var millisColor: Int
        get() = i("millis_color", 0xFF3B7DF5.toInt())
        set(v) = put("millis_color", v)

    /** 副行（时间源 / 延迟小字）颜色；0 = 自动跟随文字颜色并降透明度。 */
    var subColor: Int
        get() = i("sub_color", 0)
        set(v) = put("sub_color", v)

    var borderFlowOn: Boolean
        get() = b("border_flow_on", false)
        set(v) = put("border_flow_on", v)

    var borderFlowColor: Int
        // 0 = 自动跟随强调色；否则取预设色
        get() = i("border_flow_color", 0xFF00E5FF.toInt())
        set(v) = put("border_flow_color", v)

    /** 外圈辉光范围百分比 0~100；0 = 只留描边、无光晕。键名沿用 border_flow_speed 兼容备份。 */
    var borderFlowSpeed: Float
        get() = f("border_flow_speed", 60f)
        set(v) = put("border_flow_speed", v.coerceIn(0f, 100f))

    /** 绕边流光速度 0~100：越小越慢、越大越快。 */
    var borderFlowAnimSpeed: Float
        get() = f("border_flow_anim_speed", 50f)
        set(v) = put("border_flow_anim_speed", v.coerceIn(0f, 100f))

    /** true = 混色（绕边渐变由 [borderFlowMix] 多色组成）；false = 单色 [borderFlowColor] */
    var borderFlowMulti: Boolean
        get() = b("border_flow_multi", false)
        set(v) = put("border_flow_multi", v)

    /** 混色模式下参与绕边渐变的颜色（ARGB）；空列表回落单色。 */
    var borderFlowMix: List<Int>
        get() = s("border_flow_mix", DEFAULT_FLOW_MIX.joinToString(",")).split(",")
            .mapNotNull { it.trim().toIntOrNull() }
        set(v) = put("border_flow_mix", v.joinToString(","))

    var format: String
        get() = s("time_format", "HH:mm:ss.SSS")
        set(v) = put("time_format", v)

    var showSourceName: Boolean
        get() = b("show_source", false)
        set(v) = put("show_source", v)

    var showRtt: Boolean
        get() = b("show_rtt", false)
        set(v) = put("show_rtt", v)

    /**
     * 历史开关：穿透模式的 ✕ 已改为常驻显示，不再受此字段控制。
     * 保留字段和存取仅为兼容老配置，代码里不再读取。
     */
    @Deprecated("穿透 ✕ 已常驻，此开关无实际作用；仅为兼容旧配置保留")
    var showCloseButton: Boolean
        get() = b("show_close", true)
        set(v) = put("show_close", v)

    var clickToApp: Boolean
        get() = b("click_to_app", true)
        set(v) = put("click_to_app", v)

    /**
     * 历史开关：长按手势已改为「临时收起悬浮窗」，校时移到通知栏「立即同步」。
     * 保留字段和存取仅为兼容老配置，代码里不再读取。
     */
    @Deprecated("长按已改为临时收起，校时走通知栏；仅为兼容旧配置保留")
    var longPressSync: Boolean
        get() = b("long_press_sync", true)
        set(v) = put("long_press_sync", v)

    /**
     * 拖动悬浮窗时下方出现 ✕ 按钮，拖上去松手即关闭（所有非穿透样式通用）。
     */
    var dragToDelete: Boolean
        get() = b("drag_to_delete", true)
        set(v) = put("drag_to_delete", v)

    /** 删除圆位置：0=底部居中 1=左下 2=右下 */
    var deleteTargetPos: Int
        get() = i("delete_target_pos", 0).let { if (it in 0..2) it else 0 }
        set(v) = put("delete_target_pos", if (v in 0..2) v else 0)

    /** 删除碎片数量 24..96 */
    var shatterCount: Int
        get() = i("shatter_count", 66).coerceIn(24, 96)
        set(v) = put("shatter_count", v.coerceIn(24, 96))

    /** 删除碎片速度倍率 50..200（百分比） */
    var shatterSpeed: Int
        get() = i("shatter_speed", 100).coerceIn(50, 200)
        set(v) = put("shatter_speed", v.coerceIn(50, 200))

    /** 删除碎片时长毫秒 300..1200 */
    var shatterDuration: Int
        get() = i("shatter_duration", 620).coerceIn(300, 1200)
        set(v) = put("shatter_duration", v.coerceIn(300, 1200))

    /** 删除磁吸圈倍率（百分比 120..240，即 1.2×..2.4× 删除圆半径） */
    var deleteSnapScale: Int
        get() = i("delete_snap_scale", 160).coerceIn(120, 240)
        set(v) = put("delete_snap_scale", v.coerceIn(120, 240))

    /**
     * 穿透模式：整窗 FLAG_NOT_TOUCHABLE，点击落到底下应用；不能移动，
     * 改由独立的小 ✕ 窗口关闭。与外观样式独立，任意样式都能开。
     */
    var pierceMode: Boolean
        get() = b("pierce_mode", false)
        set(v) = put("pierce_mode", v)

    var lockPosition: Boolean
        get() = b("lock_position", false)
        set(v) = put("lock_position", v)

    /**
     * 悬浮窗明暗自适应：开启后按系统当前主题自动选一套预设配色（深底浅字 / 浅底深字），
     * 覆盖手设的底色/文字色，保证 pill / 点阵 / 穿透三种样式在任何壁纸下都有足够对比度。
     * 关闭时沿用用户手设的配色。
     */
    var overlayAutoTheme: Boolean
        get() = b("overlay_auto_theme", false)
        set(v) = put("overlay_auto_theme", v)

    var rememberPosition: Boolean
        get() = b("remember_position", true)
        set(v) = put("remember_position", v)

    var posX: Int
        get() = i("pos_x", -1)
        set(v) = put("pos_x", v)

    var posY: Int
        get() = i("pos_y", -1)
        set(v) = put("pos_y", v)

    var keepScreenOn: Boolean
        get() = b("keep_screen_on", false)
        set(v) = put("keep_screen_on", v)

    // ---------- 校时 ----------
    /**
     * 网络延迟补偿：按往返延迟的一半把时间往前推，抵消「服务器发时间戳 → 本机收到」的单程延迟。
     *
     * 默认开启。同步测得的偏移本身不含补偿，只有这里开着才会加，所以开关是真实生效的；
     * 老版本里补偿被写死在同步内部、这里再加一次，等于打开就重复补偿，故把默认值改成 true，
     * 让没动过这个开关的用户行为与之前保持一致。
     */
    var compensateDelay: Boolean
        get() = b("compensate", true)
        set(v) = put("compensate", v)

    var customOffsetMs: Int
        get() = i("custom_offset", 0)
        set(v) = put("custom_offset", v)

    var haptic: Boolean
        get() = b("haptic", true)
        set(v) = put("haptic", v)

    // ---------- 其他 ----------
    var hideFromRecents: Boolean
        get() = b("hide_recents", false)
        set(v) = put("hide_recents", v)

    // 冷启动是否自动检查一次正式版本（关于页手动检查不受此开关影响）
    var autoCheckUpdate: Boolean
        get() = b("auto_check_update", true)
        set(v) = put("auto_check_update", v)

    // ---- 全屏时钟表盘（可视化自定义） ----

    /** 极光配色方案：0 默认(主色/青/紫/粉) 1 青紫 2 暖橙 3 冰蓝 */
    var dialPalette: Int
        get() = i("dial_palette", 0).coerceIn(0, 3)
        set(v) = put("dial_palette", v.coerceIn(0, 3))

    /** 彗星拖尾长度（刻度数），越大拖尾越长 */
    var dialTrail: Int
        get() = i("dial_trail", 7).coerceIn(2, 20)
        set(v) = put("dial_trail", v.coerceIn(2, 20))

    /** 表盘刻度数：30 / 60 / 120 */
    var dialTicks: Int
        get() = i("dial_ticks", 60).let { if (it in listOf(30, 60, 120)) it else 60 }
        set(v) = put("dial_ticks", if (v in listOf(30, 60, 120)) v else 60)

    /** 背景脉动强度 0..100 */
    var dialPulse: Int
        get() = i("dial_pulse", 60).coerceIn(0, 100)
        set(v) = put("dial_pulse", v.coerceIn(0, 100))

    /** 秒字字号 sp */
    var dialSecSize: Int
        get() = i("dial_sec_size", 96).coerceIn(56, 128)
        set(v) = put("dial_sec_size", v.coerceIn(56, 128))

    /** 背景极光是否缓慢旋转 */
    var dialRotate: Boolean
        get() = b("dial_rotate", true)
        set(v) = put("dial_rotate", v)

    /** 末端发光点是否显示 */
    var dialGlow: Boolean
        get() = b("dial_glow", true)
        set(v) = put("dial_glow", v)

    /** 圆心是否显示时分 */
    var dialShowHm: Boolean
        get() = b("dial_show_hm", true)
        set(v) = put("dial_show_hm", v)

    /** 圆心是否显示毫秒 */
    var dialShowMs: Boolean
        get() = b("dial_show_ms", true)
        set(v) = put("dial_show_ms", v)

    /** 刻度线宽 1..6dp */
    var dialTickWidth: Int
        get() = i("dial_tick_width", 3).coerceIn(1, 6)
        set(v) = put("dial_tick_width", v.coerceIn(1, 6))

    /** 全屏时钟背景跟随壁纸取色：开=用主题 surface 渐变，关=用固定暗/亮底色 */
    var dialWallpaperBg: Boolean
        get() = b("dial_wallpaper_bg", true)
        set(v) = put("dial_wallpaper_bg", v)

    /** 闲置自动退出分钟数：0=不自动退出；5/10/15/30 */
    var dialIdleMinutes: Int
        get() = i("dial_idle_minutes", 0).let { if (it in listOf(0, 5, 10, 15, 30)) it else 0 }
        set(v) = put("dial_idle_minutes", if (v in listOf(0, 5, 10, 15, 30)) v else 0)

    /** 表盘刷新节流毫秒：16≈60fps / 33≈30fps */
    var dialFrameMs: Int
        get() = i("dial_frame_ms", 16).let { if (it in listOf(16, 33)) it else 16 }
        set(v) = put("dial_frame_ms", if (v in listOf(16, 33)) v else 16)

    /** 秒显示方式：0=数字翻页 1=指针扫秒；两种模式共用同一套外圈刻度与时布局 */
    var dialHandsMode: Int
        get() = i("dial_hands_mode", 0).let { if (it in 0..1) it else 0 }
        set(v) = put("dial_hands_mode", if (v in 0..1) v else 0)


    /** 时段配色：0=关闭(用所选方案) 1=自动(晨/昼/昏/夜) */
    var dialTimePalette: Int
        get() = i("dial_time_palette", 0).let { if (it in 0..1) it else 0 }
        set(v) = put("dial_time_palette", if (v in 0..1) v else 0)

    /** OLED 防烧屏：开启后表盘整体做缓慢像素漂移 */
    var dialBurnIn: Boolean
        get() = b("dial_burn_in", false)
        set(v) = put("dial_burn_in", v)

    /** 旧开关，已不参与运行逻辑；仅用于兼容旧备份导入 */
    @Deprecated("保留仅为备份兼容，不再参与运行逻辑")
    var dialLongPressExit: Boolean
        get() = b("dial_long_press_exit", false)
        set(v) = put("dial_long_press_exit", v)

    /** 旧配置，已不参与运行逻辑；仅用于兼容旧备份导入 */
    @Deprecated("保留仅为备份兼容，不再参与运行逻辑")
    var dialExitMode: Int
        get() = i("dial_exit_mode", 0).let { if (it in 0..1) it else 0 }
        set(v) = put("dial_exit_mode", if (v in 0..1) v else 0)

    /** 旧配置，当前控制条常驻且由点击切换，仅用于兼容旧备份导入 */
    @Deprecated("保留仅为备份兼容，不再参与运行逻辑")
    var dialBarEnabled: Boolean
        get() = b("dial_bar_enabled", true)
        set(v) = put("dial_bar_enabled", v)

    /** 旧配置，控制条固定居中，仅用于兼容旧备份导入 */
    @Deprecated("保留仅为备份兼容，不再参与运行逻辑")
    var dialBarPosition: Int
        get() = i("dial_bar_position", 0).let { if (it in 0..2) it else 0 }
        set(v) = put("dial_bar_position", if (v in 0..2) v else 0)

    /** 精简模式保留内容：0=仅秒 1=秒+毫秒 2=秒+时分 */
    var dialCompactMode: Int
        get() = i("dial_compact_mode", 0).let { if (it in 0..2) it else 0 }
        set(v) = put("dial_compact_mode", if (v in 0..2) v else 0)

    /** 圆心显示日期/星期一行 */
    var dialShowDate: Boolean
        get() = b("dial_show_date", false)
        set(v) = put("dial_show_date", v)

    /** 整点光效提示 */
    var dialHourEffect: Boolean
        get() = b("dial_hour_effect", false)
        set(v) = put("dial_hour_effect", v)

    /** 显示电量 */
    var dialShowBattery: Boolean
        get() = b("dial_show_battery", false)
        set(v) = put("dial_show_battery", v)

    /** 极光粒子背景：表盘周围缓慢飘动的发光粒子 */
    var dialParticles: Boolean
        get() = b("dial_particles", false)
        set(v) = put("dial_particles", v)

    /** 3D 视差表盘：跟随加速度传感器做轻微视差偏移 */
    var dialParallax: Boolean
        get() = b("dial_parallax", false)
        set(v) = put("dial_parallax", v)

    /** 全屏时钟手势演示是否已看过（只在本机首次进入时显示一次） */
    var dialGestureHintShown: Boolean
        get() = b("dial_gesture_hint_shown", false)
        set(v) = put("dial_gesture_hint_shown", v)

    /** 全屏时钟表盘皮肤：0=极光刻度（默认）、1=罗马数字、2=极简刻度、3=星轨 */
    var dialSkin: Int
        get() = i("dial_skin", 0).coerceIn(0, 3)
        set(v) = put("dial_skin", v.coerceIn(0, 3))

    /** 全屏时钟手势震动反馈 */
    /** 旧配置，已移除手势震动，仅用于兼容旧备份导入 */
    @Deprecated("保留仅为备份兼容，不再参与运行逻辑")
    var dialHaptic: Boolean
        get() = b("dial_haptic", true)
        set(v) = put("dial_haptic", v)

    /**
     * 首页滚动偏移的轻量持久化：进入全屏时钟前写一次，返回后还原现场。
     * 直接读写 sp、不走 tracked/put，避免触发全局重组。
     */
    fun saveHomeScroll(index: Int, offset: Int) {
        sp.edit { putInt("home_scroll_index", index).putInt("home_scroll_offset", offset) }
    }

    fun restoreHomeScroll(): Pair<Int, Int> =
        sp.getInt("home_scroll_index", 0) to sp.getInt("home_scroll_offset", 0)

    /** 首次启动引导是否已走完；只在本机记录，不随备份迁移（换机重新引导一次）。 */
    var onboardingShown: Boolean
        get() = b("onboarding_shown", false)
        set(v) = put("onboarding_shown", v)

    fun resetAll() {
        cache.clear()
        sp.edit { clear() }
        // 除设置本身，事件、各源校准、自定义源（含排列顺序与隐藏集）也一并清掉：
        // 用户点「恢复默认」时预期是回到全新状态，留着这些数据会出现「设置没了、事件还在」的割裂感。
        runCatching { Events.clearAll(appCtx) }
        runCatching { com.preciseclock.lh.time.Sources.resetAll(appCtx) }
        runCatching { com.preciseclock.lh.time.Clock.clearCalib(appCtx) }
        runCatching { com.preciseclock.lh.time.ReminderAlarms.cancel(appCtx) }
        // 配置清掉后，私有目录里的字体 / 岛图标 / 已下载更新包 / 崩溃栈一并清掉，
        // 否则恢复默认后这些残留文件还在，重新选对应功能会读到旧文件。
        runCatching {
            listOf("fonts", "island", "update").forEach { dir ->
                java.io.File(appCtx.filesDir, dir).listFiles()?.forEach { it.deleteRecursively() }
            }
            com.preciseclock.lh.CrashReporter.clearAll(appCtx)
        }
        // 校准清空后补偿量也要归零，否则时钟还会带着旧的 customOffset / 半程补偿
        runCatching { com.preciseclock.lh.time.Clock.applyPrefs(this) }
        bump()
    }

    /**
     * 导出成 JSON 用的扁平表。
     * schema 用来标记备份格式版本：以后字段增删可以按它决定怎么读，
     * 老备份里没有这个键（当作 schema = 1）也不会炸。
     *
     * [embedFiles]：是否把自定义字体/图标文件内容做 Base64 塞进备份。
     * 复制到剪贴板时传 false——文件可达数 MB，Base64 后更大，写进系统剪贴板会明显卡顿，
     * 而且剪贴板本就不适合传大块数据；保存到文件时传 true，换机后字体/图标才能跟着备份走。
     */
    fun export(embedFiles: Boolean = true): Map<String, Any?> = mapOf(
        "schema" to SCHEMA,
        "app_version" to com.preciseclock.lh.BuildConfig.VERSION_NAME,
        "theme_mode" to themeMode,
        // 外观主题：Miuix/Material 双风格及相关配色都要跟着备份走
        "ui_style" to uiStyle,
        "amoled" to amoled,
        "accent_seed" to accentSeed,
        "color_spec" to colorSpec,
        "palette_style" to paletteStyle,
        "app_lang" to appLang,
        "monet" to monet,
        "enable_predictive_back" to enablePredictiveBack,
        "enable_swipe_dismiss" to enableSwipeDismiss,
        "pager_interception_mode" to pagerInterceptionMode,
        "ui_scale" to uiScale,
        "floating_bar" to floatingBar,
        "fab_enabled" to fabEnabled,
        "show_home_poetry" to showHomePoetry,
        "poetry_source" to poetrySource,
        "poetry_api" to poetryApi,
        "poetry_show_origin" to poetryShowOrigin,
        "fab_size" to fabSize,
        "fab_margin_end" to fabMarginEnd,
        "fab_corner" to fabCorner,
        "fab_pad" to fabPad,
        "fab_icon_scale" to fabIconScale,
        "fab_icon" to fabIcon,
        "fab_tint" to fabTint,
        "fab_opacity" to fabOpacity,
        "fab_glass" to fabGlass,
        "blur_enabled" to blurEnabled,
        "blur_radius" to blurRadius,
        "back_distance" to backDistance,
        "wallpaper" to wallpaper,
        "overlay_window" to overlayWindow,
        "island_on" to islandOn,
        "event_remind" to eventRemind,
        "native_island" to nativeIsland,
        "overlay_style" to overlayStyle,
        "source_id" to sourceId,
        "remember_source" to rememberSource,
        "auto_interval" to autoIntervalSec,
        "auto_interval_last" to autoIntervalLastSec,
        "font_size" to fontSize,
        "clock_font" to clockFont,
        "custom_font_file" to customFontFile,
        "clock_weight" to clockWeight,
        "bg_color" to bgColor,
        "text_color" to textColor,
        "millis_color" to millisColor,
        "sub_color" to subColor,
        "border_flow_on" to borderFlowOn,
        "border_flow_color" to borderFlowColor,
        "border_flow_speed" to borderFlowSpeed,
        "border_flow_anim_speed" to borderFlowAnimSpeed,
        "border_flow_multi" to borderFlowMulti,
        "border_flow_mix" to borderFlowMix.joinToString(","),
        "time_format" to format,
        "show_source" to showSourceName,
        "show_rtt" to showRtt,
        "show_close" to showCloseButton,
         "click_to_app" to clickToApp,
         "long_press_sync" to longPressSync,
         "drag_to_delete" to dragToDelete,
         "delete_target_pos" to deleteTargetPos,
         "shatter_count" to shatterCount,
         "shatter_speed" to shatterSpeed,
         "shatter_duration" to shatterDuration,
         "delete_snap_scale" to deleteSnapScale,
         "pierce_mode" to pierceMode,
         "lock_position" to lockPosition,
        "remember_position" to rememberPosition,
        "keep_screen_on" to keepScreenOn,
        "compensate" to compensateDelay,
        "custom_offset" to customOffsetMs,
        "haptic" to haptic,
        "hide_recents" to hideFromRecents,
        "auto_check_update" to autoCheckUpdate,
        "dial_palette" to dialPalette,
        "dial_trail" to dialTrail,
        "dial_ticks" to dialTicks,
        "dial_pulse" to dialPulse,
        "dial_sec_size" to dialSecSize,
        "dial_rotate" to dialRotate,
        "dial_glow" to dialGlow,
        "dial_show_hm" to dialShowHm,
         "dial_show_ms" to dialShowMs,
         "dial_tick_width" to dialTickWidth,
         "dial_wallpaper_bg" to dialWallpaperBg,
         "dial_idle_minutes" to dialIdleMinutes,
         "dial_frame_ms" to dialFrameMs,
         "dial_hands_mode" to dialHandsMode,
         "dial_time_palette" to dialTimePalette,
         "dial_burn_in" to dialBurnIn,
         "dial_compact_mode" to dialCompactMode,
         "dial_show_date" to dialShowDate,
         "dial_hour_effect" to dialHourEffect,
         "dial_show_battery" to dialShowBattery,
         "dial_particles" to dialParticles,
         "dial_parallax" to dialParallax,
        "dial_skin" to dialSkin,
        "island_mode" to islandMode,
        "island_icon" to islandIcon,
        "island_icon_path" to islandIconPath,
        "island_icon_size" to islandIconSize,
        "island_content_on" to islandContentOn,
        "island_left_text" to islandLeftText,
        "island_right_pattern" to islandRightPattern,
        "events" to Events.exportJson(),
        // 以下都是 1.33 起才进备份的：换机后不用重建自定义源、不用重新校准、位置和字体也跟着走
        "source_state" to com.preciseclock.lh.time.Sources.exportState(appCtx),
        "calib" to com.preciseclock.lh.time.Clock.exportCalib(),
        "pos_x" to posX,
        "pos_y" to posY,
        "font_b64" to if (embedFiles) readFileB64(java.io.File(java.io.File(appCtx.filesDir, "fonts"), customFontFile)) else null,
        "island_icon_b64" to if (embedFiles) readFileB64(java.io.File(islandIconPath.ifBlank { "" })) else null
    )

    fun import(map: Map<String, Any?>) {
        lastImportOk = true
        // 全量兜住：任一步抛异常都不能让 UI 报"导入成功"后留下半截配置。
        runCatching { importBody(map) }
            .onFailure { lastImportOk = false }
    }

    /** import 的实际字段恢复逻辑，由 [import] 包一层异常兜底。 */
    private fun importBody(map: Map<String, Any?>) {
        // 备份格式版本：无 schema 视为 1。用于按版本解释历史字段语义。
        val backupSchema = (map["schema"] as? Number)?.toInt() ?: 1
        map["theme_mode"]?.let { themeMode = it.toString() }
        // 外观主题（老备份缺这些键时保留现有默认值，不影响旧格式恢复）
        map["ui_style"]?.let { uiStyle = it.toString() }
        (map["amoled"] as? Boolean)?.let { amoled = it }
        (map["accent_seed"] as? Number)?.let { accentSeed = it.toInt() }
        map["color_spec"]?.let { colorSpec = it.toString() }
        map["palette_style"]?.let { paletteStyle = it.toString() }
        // 语言只接受站内支持的取值，挡住备份里夹带的非法值（如 "fr"）写进 prefs。
        map["app_lang"]?.let { raw ->
            val v = raw.toString()
            appLang = if (v in com.preciseclock.lh.LocaleHelper.SUPPORTED) v else ""
        }
        (map["monet"] as? Boolean)?.let { monet = it }
        (map["enable_predictive_back"] as? Boolean)?.let { enablePredictiveBack = it }
        (map["enable_swipe_dismiss"] as? Boolean)?.let { enableSwipeDismiss = it }
        (map["pager_interception_mode"] as? Number)?.let { pagerInterceptionMode = it.toInt() }
        (map["ui_scale"] as? Number)?.let { uiScale = it.toFloat().coerceIn(0.8f, 1.1f) }
        (map["floating_bar"] as? Boolean)?.let { floatingBar = it }
        (map["fab_enabled"] as? Boolean)?.let { fabEnabled = it }
        (map["show_home_poetry"] as? Boolean)?.let { showHomePoetry = it }
        map["poetry_source"]?.let { raw ->
            val v = raw.toString()
            // 旧备份里的 jinrishici 归一到新的 online。
            poetrySource = if (v == "jinrishici") "online" else v
        }
        map["poetry_api"]?.let { poetryApi = it.toString() }
        (map["poetry_show_origin"] as? Boolean)?.let { poetryShowOrigin = it }
        (map["fab_size"] as? Number)?.let { fabSize = it.toInt().coerceIn(44, 72) }
        (map["fab_margin_end"] as? Number)?.let { fabMarginEnd = it.toInt().coerceIn(12, 64) }
        (map["fab_corner"] as? Number)?.let { fabCorner = it.toInt().coerceIn(0, 50) }
        (map["fab_pad"] as? Number)?.let { fabPad = it.toInt().coerceIn(0, 48) }
        (map["fab_icon_scale"] as? Number)?.let { fabIconScale = it.toInt().coerceIn(30, 70) }
        // 老备份只有 circle / squircle 两档，换算成圆角百分比：正圆 50，圆角方 28
        (map["fab_shape"] as? String)?.let { legacy ->
            if (map["fab_corner"] == null) {
                fabCorner = if (legacy == "squircle") 28 else 50
            }
        }
        (map["fab_icon"] as? String)?.let { fabIcon = it }
        (map["fab_tint"] as? String)?.let { fabTint = it }
        (map["fab_opacity"] as? Number)?.let { fabOpacity = it.toInt().coerceIn(40, 100) }
        (map["fab_glass"] as? Boolean)?.let { fabGlass = it }
        (map["blur_enabled"] as? Boolean)?.let { blurEnabled = it }
        (map["blur_radius"] as? Number)?.let { blurRadius = it.toInt().coerceIn(0, 30) }
        (map["back_distance"] as? Number)?.let { backDistance = it.toInt().coerceIn(20, 100) }
        map["wallpaper"]?.let { wallpaper = it.toString() }
        (map["overlay_window"] as? Boolean)?.let { overlayWindow = it }
        (map["island_on"] as? Boolean)?.let { islandOn = it }
        (map["event_remind"] as? Boolean)?.let { eventRemind = it }
        // 老备份只有 display_mode，按同样规则翻译一次
        map["display_mode"]?.let { m ->
            if (map["overlay_window"] == null) overlayWindow = m.toString() != "island"
            if (map["island_on"] == null) islandOn = m.toString() == "island" || m.toString() == "both"
        }
        (map["native_island"] as? Boolean)?.let { nativeIsland = it }
        map["overlay_style"]?.let { overlayStyle = it.toString() }
        // 旧版「移动模式」并入锁定位置：moving=true 表示当时未锁定；没有显式锁定记录时据此放开拖动
        (map["overlay_moving"] as? Boolean)?.let { moving ->
            if (moving && map["lock_position"] == null) lockPosition = false
        }
        map["source_id"]?.let { sourceId = it.toString() }
        (map["remember_source"] as? Boolean)?.let { rememberSource = it }
        (map["auto_interval"] as? Number)?.let { autoIntervalSec = it.toInt().coerceIn(0, 300) }
        (map["auto_interval_last"] as? Number)?.let { autoIntervalLastSec = it.toInt() }
        (map["font_size"] as? Number)?.let { fontSize = it.toInt() }
        map["clock_font"]?.let { clockFont = it.toString() }
        // 文件名过一遍与 setter 同一把正则，挡住备份里夹带路径分隔符/非法字符的脏值
        map["custom_font_file"]?.let { raw ->
            customFontFile = raw.toString().takeIf { it.matches(Regex("[A-Za-z0-9._-]{1,120}")) } ?: ""
        }
        map["clock_weight"]?.let { clockWeight = it.toString() }
        (map["bg_color"] as? Number)?.let { bgColor = it.toInt() }
        (map["text_color"] as? Number)?.let { textColor = it.toInt() }
        (map["millis_color"] as? Number)?.let { millisColor = it.toInt() }
        (map["sub_color"] as? Number)?.let { subColor = it.toInt() }
        (map["border_flow_on"] as? Boolean)?.let { borderFlowOn = it }
        (map["border_flow_color"] as? Number)?.let { borderFlowColor = it.toInt() }
        (map["border_flow_speed"] as? Number)?.let { raw ->
            // schema>=3 存的是 0~100 百分比，直接钳取；旧备份（<=2）才是 0.5~2.0 倍率。
            // 之前不看版本、只要 <=2 就当倍率，导致新格式里用户设的 1%/2% 被放大成 50%/100%。
            val v = raw.toFloat()
            borderFlowSpeed = if (backupSchema >= 3) v.coerceIn(0f, 100f)
                              else (v / 2f * 100f).coerceIn(0f, 100f)
        }
        (map["border_flow_anim_speed"] as? Number)?.let { borderFlowAnimSpeed = it.toFloat() }
        (map["border_flow_multi"] as? Boolean)?.let { borderFlowMulti = it }
        (map["border_flow_mix"] as? String)?.let { raw ->
            val parsed = raw.split(",").mapNotNull { it.trim().toIntOrNull() }
            if (parsed.isNotEmpty()) borderFlowMix = parsed
        }
        map["time_format"]?.let { format = it.toString() }
        (map["show_source"] as? Boolean)?.let { showSourceName = it }
        (map["show_rtt"] as? Boolean)?.let { showRtt = it }
        (map["show_close"] as? Boolean)?.let { showCloseButton = it }
        (map["click_to_app"] as? Boolean)?.let { clickToApp = it }
        (map["long_press_sync"] as? Boolean)?.let { longPressSync = it }
        (map["drag_to_delete"] as? Boolean)?.let { dragToDelete = it }
        (map["delete_target_pos"] as? Number)?.let { deleteTargetPos = it.toInt() }
        (map["shatter_count"] as? Number)?.let { shatterCount = it.toInt() }
        (map["shatter_speed"] as? Number)?.let { shatterSpeed = it.toInt() }
        (map["shatter_duration"] as? Number)?.let { shatterDuration = it.toInt() }
        (map["delete_snap_scale"] as? Number)?.let { deleteSnapScale = it.toInt() }
        (map["pierce_mode"] as? Boolean)?.let { pierceMode = it }
        (map["lock_position"] as? Boolean)?.let { lockPosition = it }
        (map["remember_position"] as? Boolean)?.let { rememberPosition = it }
        (map["keep_screen_on"] as? Boolean)?.let { keepScreenOn = it }
        (map["compensate"] as? Boolean)?.let { compensateDelay = it }
        (map["custom_offset"] as? Number)?.let { customOffsetMs = it.toInt().coerceIn(-3_600_000, 3_600_000) }
        (map["haptic"] as? Boolean)?.let { haptic = it }
        (map["hide_recents"] as? Boolean)?.let { hideFromRecents = it }
        (map["auto_check_update"] as? Boolean)?.let { autoCheckUpdate = it }
        (map["dial_palette"] as? Number)?.let { dialPalette = it.toInt() }
        (map["dial_trail"] as? Number)?.let { dialTrail = it.toInt() }
        (map["dial_ticks"] as? Number)?.let { dialTicks = it.toInt() }
        (map["dial_pulse"] as? Number)?.let { dialPulse = it.toInt() }
        (map["dial_sec_size"] as? Number)?.let { dialSecSize = it.toInt() }
        (map["dial_rotate"] as? Boolean)?.let { dialRotate = it }
        (map["dial_glow"] as? Boolean)?.let { dialGlow = it }
        (map["dial_show_hm"] as? Boolean)?.let { dialShowHm = it }
        (map["dial_show_ms"] as? Boolean)?.let { dialShowMs = it }
        (map["dial_tick_width"] as? Number)?.let { dialTickWidth = it.toInt() }
        (map["dial_wallpaper_bg"] as? Boolean)?.let { dialWallpaperBg = it }
        (map["dial_idle_minutes"] as? Number)?.let { dialIdleMinutes = it.toInt() }
        (map["dial_frame_ms"] as? Number)?.let { dialFrameMs = it.toInt() }
        (map["dial_hands_mode"] as? Number)?.let { dialHandsMode = it.toInt() }
        (map["dial_time_palette"] as? Number)?.let { dialTimePalette = it.toInt() }
        (map["dial_burn_in"] as? Boolean)?.let { dialBurnIn = it }
        (map["dial_compact_mode"] as? Number)?.let { dialCompactMode = it.toInt() }
        (map["dial_show_date"] as? Boolean)?.let { dialShowDate = it }
        (map["dial_hour_effect"] as? Boolean)?.let { dialHourEffect = it }
        (map["dial_show_battery"] as? Boolean)?.let { dialShowBattery = it }
        (map["dial_particles"] as? Boolean)?.let { dialParticles = it }
        (map["dial_parallax"] as? Boolean)?.let { dialParallax = it }
        (map["dial_skin"] as? Number)?.let { dialSkin = it.toInt() }
        map["island_mode"]?.let { islandMode = it.toString() }
        map["island_icon"]?.let { islandIcon = it.toString() }
        map["island_icon_path"]?.let { islandIconPath = it.toString() }
        (map["island_icon_size"] as? Number)?.let { islandIconSize = it.toInt() }
        (map["island_content_on"] as? Boolean)?.let { islandContentOn = it }
        map["island_left_text"]?.let { islandLeftText = it.toString() }
        map["island_right_pattern"]?.let { islandRightPattern = it.toString() }
        map["events"]?.let { Events.restoreJson(appCtx, it.toString()) }
        map["source_state"]?.let { com.preciseclock.lh.time.Sources.importState(appCtx, it.toString()) }
        map["calib"]?.let { com.preciseclock.lh.time.Clock.importCalib(appCtx, it.toString()) }
        // -1 是「未手动定位、跟随默认位置」的哨兵值，不能 coerce 成 0
        //（否则导入备份后悬浮窗跑到屏幕左上角）。允许 -1 或 0~10000。
        (map["pos_x"] as? Number)?.let { v -> posX = v.toInt().let { if (it == -1) -1 else it.coerceIn(0, 10_000) } }
        (map["pos_y"] as? Number)?.let { v -> posY = v.toInt().let { if (it == -1) -1 else it.coerceIn(0, 10_000) } }
        (map["font_b64"] as? String)?.takeIf { it.isNotBlank() }?.let { b64 ->
            if (writeB64(java.io.File(appCtx.filesDir, "fonts"), customFontFile, b64) == null) {
                lastImportOk = false
            }
        }
        (map["island_icon_b64"] as? String)?.takeIf { it.isNotBlank() }?.let { b64 ->
            // 备份里的 path 是旧机绝对路径，不能直接用：文件落到新机目录后，
            // 必须把 path 回写成新机的真实绝对路径，否则岛服务按旧路径解码会失败、静默回退时钟图标。
            val dir = java.io.File(appCtx.filesDir, "island")
            val name = islandIconPath.substringAfterLast('/').ifBlank { "island.png" }
            val written = writeB64(dir, name, b64)
            if (written == null) lastImportOk = false
            // 写盘失败（目录不可建 / base64 损坏 / 超上限）时把路径清空：
            // 留着旧机的绝对路径只会让岛一直按一个本机不存在的文件解码失败，界面上还显示「自定义」。
            islandIconPath = written?.absolutePath ?: ""
        }
        // 字体只在文件真的存在时才保持「自定义」；否则静默回落系统字，避免界面显示自定义但实际是默认字体
        if (clockFont == "custom" &&
            !java.io.File(java.io.File(appCtx.filesDir, "fonts"), customFontFile).isFile
        ) {
            clockFont = "sans"
            customFontFile = ""
        }
        // 岛图标同理：标成「自定义」但文件不在本机（写盘失败 / 备份内没带图）时回落到内置时钟图标，
        // 别让设置页显示一个永远渲染不出来的自定义项。
        if (islandIcon == "custom" && !java.io.File(islandIconPath).isFile) {
            islandIcon = "clock"
            islandIconPath = ""
        }
        // 备份里的源可能已经不存在（删过自定义源 / 老备份）→ 回退到系统时间，
        // 否则 currentId 会一直挂着一个查不到的 id，界面显示的仍是旧源的偏移。
        val sources = com.preciseclock.lh.time.Sources
        if (sources.ALL.none { it.id == sourceId }) sourceId = sources.SYSTEM.id
        // 导入后立刻把新的源与校准用上，不需要用户重启 App：applyPrefs 刷新补偿量，select 取新偏移。
        runCatching {
            com.preciseclock.lh.time.Clock.applyPrefs(this)
            com.preciseclock.lh.time.Clock.select(sourceId)
        }
        // 导入可能把 overlayOn/overlayWindow/islandOn 从关改成开；
        // 只写偏好不够，得让悬浮窗/岛服务立刻按新开关拉起，否则要重启 App 才生效。
        runCatching { com.preciseclock.lh.overlay.OverlayController.apply(appCtx) }
        bump()
    }

    /** 备份里的文件上限：超过就跳过（避免一个 10MB 字体把备份文件撑到不可用） */
    private val MAX_EMBED_BYTES = 8L * 1024 * 1024

    private fun readFileB64(file: java.io.File?): String? {
        if (file == null || !file.isFile || file.length() <= 0) return null
        if (file.length() > MAX_EMBED_BYTES) return null
        return runCatching {
            android.util.Base64.encodeToString(file.readBytes(), android.util.Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun writeB64(dir: java.io.File, name: String, b64: String): java.io.File? {
        if (name.isBlank()) return null
        return runCatching {
            if (!dir.exists() && !dir.mkdirs()) return@runCatching null
            val bytes = android.util.Base64.decode(b64, android.util.Base64.NO_WRAP)
            if (bytes.size > MAX_EMBED_BYTES) return@runCatching null
            java.io.File(dir, name).also { it.writeBytes(bytes) }
        }.getOrNull()
    }

    companion object {
        /**
         * 备份格式版本：2 起带 schema 字段；
         * 3 起 border_flow_speed 存的是 0~100 百分比（2 及以前是 0.5~2.0 倍率）。
         */
        const val SCHEMA = 3

        /** 悬浮窗默认坐标：总览页与悬浮窗页的「重置位置」共用，避免两处默认值漂移。 */
        const val DEFAULT_POS_X = 40
        const val DEFAULT_POS_Y = 300

        /** 混色默认五色：青、蓝、紫、粉、黄。 */
        val DEFAULT_FLOW_MIX = listOf(
            0xFF00E5FF.toInt(), 0xFF3B7DF5.toInt(), 0xFF9D4EDD.toInt(),
            0xFFFF5E9C.toInt(), 0xFFFFD60A.toInt()
        )

        /** 进程级单例，内部只持有 applicationContext，不会泄漏 Activity */
        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: Prefs? = null

        fun get(ctx: Context): Prefs =
            instance ?: synchronized(this) {
                instance ?: Prefs(ctx).also { instance = it }
            }
    }
}
