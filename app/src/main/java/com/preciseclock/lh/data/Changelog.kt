package com.preciseclock.lh.data

import com.preciseclock.lh.R

/**
 * 更新日志条目分类。枚举顺序即应用内与 CHANGELOG.md 里的展示顺序。
 * 标签走字符串资源，便于中英双语。
 */
enum class ChangelogCategory(val labelRes: Int) {
    Added(R.string.changelog_cat_added),
    Fixed(R.string.changelog_cat_fixed),
    Improved(R.string.changelog_cat_improved),
    Changed(R.string.changelog_cat_changed),
    Removed(R.string.changelog_cat_removed),
}

/** 单条变更：分类 + 文案 */
data class ChangelogEntry(val category: ChangelogCategory, val zh: String, val en: String)

/** 一个版本块：版本号、发布日期（取不到为 null）、条目列表，新版本在前 */
data class ChangelogVersion(
    val version: String,
    val date: String?,
    val entries: List<ChangelogEntry>,
)

/**
 * 应用内更新日志与仓库 CHANGELOG.md 的唯一数据源。
 * 历史版本在归档前没有建 GitHub Release、本地提交历史也被压缩，取不到真实发布日期，
 * 故 date 留空；后续每发一个版本补上对应日期。
 */
val CHANGELOG: List<ChangelogVersion> = listOf(
    ChangelogVersion(
        "2.30", "2026-12-24", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "校时历史新增偏差趋势图：按时间画出偏差折线，带 0ms 基准线、失败标记与偏差统计，点击查看详情",
                "New: an offset trend chart in sync history with a 0ms baseline, failure markers and offset stats; tap a point for details",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "新增沉浸式全屏时钟：长按首页时钟卡进入，圆环进度表盘配圆心校准时间与毫秒，秒支持数字翻转与指针扫秒；四套皮肤无封闭外圈，翻页秒采用真实四层 split-flap 上翻",
                "New: an immersive fullscreen clock opened by long-pressing the home clock card, with a ring-progress dial, calibrated time and live milliseconds, flipping digits or a sweeping hand, open-rim skins and a true four-layer split-flap second flip",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "显示页新增「全屏时钟」设置，与悬浮窗／超级岛并列并实时预览：表盘样式、极光刻度、背景动效、配色、显示内容与行为分组，支持静态精简、闲置自动退出与 30/60 FPS",
                "New: fullscreen clock settings in the Display page alongside the floating window and island, with live preview, grouped into dial style, aurora ticks, background & effects, colors, content and behavior, plus static simple mode, idle auto-exit and 30/60 FPS",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "悬浮窗删除效果可调：删除圆位置、碎片数量／速度／时长与磁吸范围",
                "New: overlay delete-effect controls for delete-circle position, shard count, speed, duration and magnetic snap range",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "悬浮窗拖到 ✕ 新增碎片发散退场动画：接近时本体缩小变淡、✕ 呼吸提示与磁吸判定，两段震动先向 ✕ 收敛再碎成三层取真实像素色的辉光细屑，Canvas 绘制删除圆消除裁边，穿透与移动模式同样接入",
                "New: a shatter exit animation when dragging the overlay onto ✕ — the capsule shrinks and fades as it nears ✕, the circle breathes with a magnetic snap zone, two-stage haptics lead to a converge and a burst of three layers of glow shards sampled from the overlay's own pixels, with a Canvas-drawn delete circle and support for pierce and move-position modes",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "启动遮罩适配系统深浅色：日间纯白底配深线，夜间纯黑底配亮线，状态栏图标同步切换，不再深色下发白；描边更纤细，指针扫入归位，API31+ 保底 320ms 播完动画",
                "Fix: the splash screen follows system light/dark with pure white and dark lines or pure black and bright lines, matching status-bar icon tint, a slimmer stroke and a hand sweep into place, held for at least 320ms on API31+ so the animation finishes",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "全屏时钟交互收敛为轻点切换控制条／返回键退出／锁定冻结动效，锁定仅留解锁按钮并禁用返回键；移除双击精简、上下滑锁定与键栏自动淡出",
                "Fix: fullscreen clock interaction is now tap to toggle the bar, Back to exit and lock to freeze animations, with only an Unlock button in locked mode; removed double-tap simplify, swipe lock and auto-hiding bar",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "悬浮窗交互细节：收敛中断回滚坐标、锁定松手未落入删除 220ms 回弹、删除圆呼吸前取消未完成淡入；前台隐藏时同步停掉流光动画",
                "Fix: overlay interaction details — roll back coordinates if converge is cancelled, 220ms spring-back on locked release, cancel pending fade-in before the delete circle breathes, and stop the border glow animation while hidden in the foreground",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "主题页界面缩放升级为 80%–110% 无极滑块，点击百分比可精确输入",
                "Improved: theme-page UI scale is now a continuous 80%–110% slider with exact percentage input",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "全屏时钟观感打磨：圆形表盘入口图标、对称淡入淡出、十位个位独立翻转、指针模式单行时间、图标去重、毫秒色三端共用",
                "Improved: fullscreen clock polish — round dial entry icon, symmetric fade, independent tens/ones flipping, single-line hand-mode time, distinct icons and one shared millisecond color",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "全屏时钟后台省电：后台或锁屏停帧循环并暂停闲置计时，锁屏常亮改 1fps 刷秒，锁定冻结动效并注销视差传感器",
                "Improved: fullscreen clock power saving — stops the frame loop and idle timer when backgrounded or locked, uses a 1fps live clock on the lock screen, and freezes animations and unregisters the tilt sensor when locked",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "性能与流畅度：悬浮窗拖动 Choreographer 合帧并复用 Span，全屏时钟零重组、秒边界即时翻数、日期每分钟检查",
                "Improved: smoother performance — overlay dragging coalesces via Choreographer with Span reuse, and the fullscreen clock avoids recomposition, flips at exact second boundaries and checks the date once a minute",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "全屏时钟设置重排与稳定性：刻度等比缩放、挖孔屏与锁屏常亮适配、风格切换不跳首页、设置按钮修复、设置直达保留返回栈",
                "Improved: reorganized fullscreen clock settings and stability — proportional tick scaling, cutout and show-when-locked support, no jump to Home on style switch, fixed Settings button, and Settings shortcut preserving the back stack",
            ),
        ),
    ),
    ChangelogVersion(
        "2.22", "2026-12-18", listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复备份导出卡顿：导出改到后台线程执行；复制到剪贴板时不再嵌入字体/图标的大体积 Base64，改为只带路径的精简备份，瞬间完成；需要连字体一起备份请用「保存到文件」",
                "Fix: backup export now runs off the main thread; copying to clipboard no longer embeds large font/icon Base64 — it uses a compact backup with paths only, so it completes instantly. Use \"Save to file\" to include fonts",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复备份导出与导入没有提示：导出成功、导入成功/失败、解析失败均改用系统 Toast 明确提示",
                "Fix: backup export/import now give clear feedback — success, failure and parse errors all show a system toast",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "开启壁纸取色时，赞赏弹窗的标题与「感谢您的支持」文字跟随壁纸主色",
                "Improved: with wallpaper colors on, the donate dialog title and the \"Thanks for your support\" text follow the wallpaper primary color",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "版本代码回归日期标准：2.22 为 26121802（2026-12-18 第 2 次编译），此前 2.20/2.21 将版本号误填入日期位。因新代码低于 2.21，无法直接覆盖安装，请先导出配置备份并卸载旧版",
                "Changed: versionCode returns to the date format — 2.22 is 26121802 (2026-12-18, 2nd build); 2.20/2.21 had the version number in the date field. As this code is lower than 2.21, overwrite updates won't work — export a backup and uninstall the old version first",
            ),
        ),
    ),
    ChangelogVersion(
        "2.21", "2026-12-18", listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "应用内下载 APK 时优化进度条刷新，避免频繁更新导致的进度条跳动",
                "Fix: smoothed APK download progress updates so the bar no longer jitters",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "捐赠名单改为从仓库实时拉取，不再内置写死的名单；显示的都是真实拉取到的数据",
                "Improved: the donor list is now fetched live from the repository instead of a bundled hard-coded list",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "捐赠名单改为每天首次打开 App 时自动刷新一次，同一天重复打开不再请求；拉取失败时显示上次成功获取的内容",
                "Improved: the donor list refreshes once a day on first open; later opens that day skip the request and a failed fetch keeps the last successful list",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "增加多个下载镜像，提升捐赠名单在国内网络的拉取成功率",
                "Improved: added more mirrors so the donor list loads more reliably on domestic networks",
            ),
        ),
    ),
    ChangelogVersion(
        "2.20", "2026-12-18", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "一言支持多数据源：今日诗词 v1／v2、Hitokoto 及其文学／诗词分类，按返回格式自动识别，设置里可一键切换",
                "New: multiple quote sources — Jinrishici v1/v2 and Hitokoto (literature / poetry), auto-detected with one-tap switching in settings",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "捐赠名单改为每次打开自动刷新，从仓库拉取最新数据，断网时回退内置；人数和金额随名单更新",
                "New: the donor list refreshes on every open from the repository, falling back to bundled data offline; count and total update with it",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "新增快捷设置磁贴，一键开关悬浮窗和超级岛，状态与 App 实时同步",
                "New: a Quick Settings tile toggles the overlay and island, kept in sync with the app",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "新增主题页与深色夜间配色；补齐首次启动引导、预测返回手势和后台保活设置",
                "New: a theme page with night colors, plus onboarding, predictive-back gestures and background-survival settings",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复「换一句」只弹提示、首页却不更新的问题；一言改为本地持久化，冷启动不再先显示随机句再跳变",
                "Fix: Next quote now updates the home card; quotes are saved locally so cold starts no longer jump from a random line",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复切回首页时浮钮光晕闪出方角：去掉淡入时的半透明合成层，光晕始终为圆形",
                "Fix: the launch button's glow no longer flashes a square corner when returning home",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复月度事件月末漂移：1 月 31 日的重复事件不再永远停在 28 日，短月取月末、下月恢复原日",
                "Fix: monthly events no longer drift — a 31st clamps to month-end but returns to the 31st afterwards",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复修改系统时间后闹钟不重排的问题，事件提醒按新的系统时间正常触发",
                "Fix: changing the system time now re-schedules event alarms correctly",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复备份导入的三个问题：语言被系统覆盖、任意 JSON 被当成有效备份、失败时误报成功",
                "Fix: backup import no longer loses the imported language, accepts random JSON, or reports false success",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复切换液态玻璃模糊档位时偶发的界面错乱和崩溃",
                "Fix: switching the liquid-glass blur tier no longer causes glitches or crashes",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复超级岛切换自定义格式时秒数回退、切换图标后内存不释放、倒计时状态变化时刷新频率不跟随",
                "Fix: island time no longer jumps on format switch, recycled icons free memory, and tick rate follows countdowns",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复悬浮窗校时过期提示被历史错误遮住、切前后台偶发闪窗、拖到删除按钮时动画跳变或松手卡顿",
                "Fix: stale-calibration yellow shows again, window no longer flickers on app switches, and drag-to-delete animates smoothly",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复提醒闹钟与自动同步的边界问题：稍后提醒跨重启残留、删除事件后仍会响、通知冲突与并发重复请求",
                "Fix: stale snooze alarms, post-delete reminders, notification collisions and duplicate sync requests are all cleared",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复取色器自动模式状态残留、崩溃日志中文截断乱码、后台页面用错语言、网络请求异常时连接未释放",
                "Fix: color-picker reset, Chinese crash-log truncation, background locale and leaked network connections",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "更新检查改为三路并行，最长等待由约 18 秒缩短到 6 秒，取消后不再继续请求",
                "Improved: update checks run in parallel, cutting the worst-case wait from ~18s to 6s and honoring cancellation",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "一言结果持久化并延长缓存时间，减少联网请求；并发刷新串行化，避免内容错乱和重复请求",
                "Improved: quotes are cached on disk with a longer window, and concurrent refreshes are serialized",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "启动图标缩小约 22%；磁贴和浮钮状态主动刷新；模糊强度备份范围统一",
                "Improved: a smaller startup icon, proactive tile/button state refresh and consistent blur-radius backup",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "联网一言来源标识统一为 online（兼容旧备份）；隐私协议按当前功能重写，开关提示文案统一",
                "Changed: the online quote source key is now online (old backups still work); privacy policy and toggle wording updated",
            ),
        )
    ),
    ChangelogVersion(
        "2.11", "2026-12-16", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "校时历史：本机保存最近 20 条同步记录（时差／RTT／波动／样本数／成败原因），点首页时间源行查看",
                "New: sync history keeps the last 20 records (offset / RTT / spread / samples / outcome) on device, viewable from the home time-source row",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "校时质量体系：按采样一致性判定稳定／一般／不稳定／样本少，在时间源行直接显示",
                "New: sync quality rated by sample consistency (stable / fair / unstable / few samples), shown on the time-source row",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "悬浮窗拖动到下方 × 临时收起；穿透模式点击落到底下 App，用独立 ✕ 小窗关闭",
                "New: drag the overlay onto the × below to temporarily dismiss it; pierce mode passes taps through, closed via a separate ✕ window",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "首页「启动显示」入口：浮钮可关，关掉后回到操作组；启动后留在应用内",
                "New: a home Start-display entry; the floating button can be turned off and falls back to the actions group, staying in the app",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "关于页「支持作者」赞赏弹窗，赞赏码随主题／Monet 配色着色",
                "New: a Support-author donate dialog in About, with the code tinted to the theme / Monet colors",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "首页流畅度：毫秒显示不再驱动整页重组，秒级状态降为每半秒更新，时钟文字独立刷新",
                "Improved: home smoothness — milliseconds no longer recompose the whole page, second-level state updates every half second, clock text refreshes on its own",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "悬浮窗流畅度：逐帧跳过相同文字赋值与窗口重排，90/120Hz 屏不再空转",
                "Improved: overlay smoothness — skips identical text writes and window relayouts each frame, no idle spinning on 90/120Hz screens",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "版本号简化为「2.11」，去掉括号里的日期序号与 V 前缀；日期序号只留在内部版本码用于递增",
                "Improved: version name simplified to 2.11, dropping the date sequence and V prefix; the sequence stays only in the internal version code",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "穿透 ✕ 与毫秒间距错位：按文字实际右缘定位，位数变化（.7→.10、切倒计时）同步跟随",
                "Fix: pierce ✕ no longer drifts from the milliseconds — it tracks the text's real right edge as digits change (.7→.10, countdown)",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "校时质量与「时差」语义混淆：改为「稳定 · 波动Xms」，区分精密度与准确度",
                "Fix: quality vs. offset confusion — now shown as Stable · spread Xms, separating precision from accuracy",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "开机／进程恢复误拉起已临时收起的悬浮窗；浮钮关闭后回退到操作组启动入口",
                "Fix: boot / process restore no longer revives a temporarily dismissed overlay, and the actions-group entry returns after turning off the button",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "启动瞬间透出桌面闪白：启动窗与遮罩统一背景色并保持不透明",
                "Fix: startup no longer flashes the desktop — the window and splash share one opaque background",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "NTP 校时改为并发查询多个时间源，取平均更快完成，不再逐个等待超时",
                "Improved: NTP sync now queries multiple time sources in parallel and averages them, finishing quickly instead of waiting on each timeout",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "同步入口精简：删掉时间源页重复的自动同步开关，间隔统一在「同步设置」里调整；路由名改为「同步设置」",
                "Improved: simplified sync entries — removed the duplicate auto-sync switch on the time-source page; interval is set only in Sync Settings, which is also the new route name",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "全面精简一级、二级页面文案：悬浮窗、超级岛、外观、启动浮钮及时间／显示／设置／关于页的标题与介绍更易读；去掉首页时间源后的小箭头",
                "Improved: wording across primary and secondary screens — overlay, island, appearance, launch button and Time/Display/Settings/About pages are easier to read; removed the small arrow after the home time source",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "启动浮钮提示文案不再别扭，「已启动已启用的显示方式」等改为「显示已启动／已停止」",
                "Fix: rewrote awkward launch-button toasts — the old enabled-channel wording is now simply Display started / stopped",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "悬浮窗关闭统一为「临时收起」（主页按钮可重启，开关不变）；立即校时集中在通知栏与首页",
                "Changed: closing the overlay now means temporarily dismissing it (restartable, setting unchanged); immediate sync lives in the notification and home page",
            ),
        )
    ),
    ChangelogVersion(
        "2.1", "2026-12-15", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "子页顶栏加入「回首页」，深层页面一键返回",
                "New: a Back-to-home action in subpage top bars for one-tap return",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "通知／超级岛跳转事件时自动定位并高亮目标",
                "New: notifications and the island open and highlight the target event",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "首次引导授权返回后自动重测权限；备份导入前二次确认并预览覆盖内容",
                "New: onboarding rechecks permissions on return, and backup import confirms and previews before overwriting",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "MD3 下拉菜单锚定按压点、靠边翻转、长列表限高滚动；滑块行底色对齐并改为松手提交",
                "Improved: MD3 menus anchor to taps, flip near edges and scroll when long; slider rows match cards and commit on release",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "悬浮窗 ✕ 与超级岛通知各自独立关闭；首页浮钮启动后停留应用内",
                "Improved: the overlay ✕ and island notification close independently; the home button no longer backgrounds the app",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "主题选项重命名归类；自动检查更新并入关于页；日志摘要优先、细节折叠",
                "Improved: clearer theme names, auto-update check merged into About, and a concise log with collapsible details",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "隐私协议语言跟随应用内设置；胶囊样式尊重自定义字体",
                "Improved: the privacy policy follows the in-app language and the pill style honors custom fonts",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "权限拒绝后开关假开启、撤销后状态不刷新",
                "Fix: no fake-on toggle after denial, and status refreshes when permission is revoked",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "稍后提醒被后台重排取消；倒计时与闹钟时间基准错位",
                "Fix: snooze survives rescheduling, and countdown and alarms share one time base",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "切换时间源残留旧错误；系统改时后闹钟判定偏差",
                "Fix: stale errors no longer linger after source switches, and alarms stay consistent after clock changes",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "备份遗漏主题／配色／诗词字段、导入后悬浮窗未拉起；流光速度与默认坐标换算错误",
                "Fix: backups include theme, colors and poetry, restore starts the overlay, and glow speed / default coordinates convert correctly",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "回首页重复入栈丢页签；事件 tab 被弹回；自定义源删除未切时钟、正则错误静默降级",
                "Fix: back-to-home keeps its tab, event tabs stay put, and custom-source deletion and regex validation behave correctly",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "MD3 开关叉号隐形、信息行误可点、禁用态与标题字号不齐",
                "Fix: MD3 switch off-icon visible, info rows not clickable, and consistent disabled / title styling",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "自动同步由首页移至时间源页统一控制",
                "Changed: auto-sync is controlled from the Time Sources page instead of the home page",
            ),
        )
    ),
    ChangelogVersion(
        "2.0", "2026-12-15", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "第二套 Material 3 界面风格：与 Miuix（HyperOS 风格，默认）并列，设置里随时切换，功能与数据完全共用，切回无损；主题系统按 Material Expressive 重写，卡片、开关、下拉、滑块、对话框、按钮、输入框全部为 M3 组件",
                "A second Material 3 UI style alongside Miuix (HyperOS style, the default), switchable anytime from settings with shared features and data and no loss when switching back; the theme is rebuilt on Material Expressive, and cards, switches, dropdowns, sliders, dialogs, buttons and text fields are all M3 components",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "Monet 高级配色：开启壁纸取色后可调强调色、色彩主题（2021 / 2025）、色彩风格（标准 / 鲜艳 / 表现 / 中性 / 单色），另设独立 AMOLED 纯黑背景开关；低版本无取色能力时回退内置蓝色种子",
                "Advanced Monet colors: with wallpaper colors on, set the accent color, color spec (2021 / 2025) and color style (tonal, vibrant, expressive, neutral, monochrome), plus a separate AMOLED pure-black background toggle; devices without dynamic color fall back to a built-in blue seed",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "首页每日诗词：顶部显示一句诗词，点击换一句，纪念日显示纪念句；设置页新增独立「诗词」入口，可调显示开关、数据来源（今日诗词在线 / 本地内置）、API 地址、出处显隐，也可手动换一句；联网失败自动回退本地",
                "A daily poem on the home page: one line at the top, tap for another, with commemorative lines on special days; a dedicated Poetry entry in settings controls visibility, source (Jinrishici online or bundled local), API address and attribution, and offers a manual refresh; network failures fall back to the local set",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "桌面图标支持 Android 13 主题单色层，跟随系统主题着色",
                "Launcher icon supports the Android 13 themed monochrome layer and follows the system theme color",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "悬浮窗长按即时校时，带震动反馈与状态点提示，可在设置关闭；通知栏新增「立即同步」「移动位置」两项操作",
                "Long-press the overlay for about half a second to re-calibrate on the spot, with haptic feedback and a status dot and an option to disable it; the notification gains Sync now and Move position actions",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "事件提醒提前量支持 1–720 分钟自定义；时间源列表显示健康度（未测试 / 正常 / 不稳定 / 不可用），同步后即时刷新",
                "Event lead time is customizable from 1 to 720 minutes; the source list shows health (untested, healthy, unstable, unreachable) and refreshes right after a sync",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "悬浮窗显示时间改按帧 vsync 时刻计算，不再以 frameTimeNanos 推算绝对时间，消除回调到上屏的数毫秒延迟，并修复深度睡眠后时间跳变",
                "The overlay clock is now computed from the frame's vsync timestamp instead of deriving absolute time from frameTimeNanos, removing the few milliseconds between callback and screen and the time jump after deep sleep",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "超级岛倒计时改用真实校正时间计算，与悬浮窗同源，不再提前约 260ms 归零",
                "The Super Island countdown now counts from the real calibrated time, in sync with the overlay, and no longer hits zero about 260ms early",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "多源校时修正：主源样本充足时只在主源内按 offset 取中位数，主源不足才按缺口补备用源，备用偏移不再混入主源结果；自动同步改为共享可取消任务，重复操作不再堆积网络请求，Doze 闹钟关闭后同步撤销",
                "Fixed multi-source sync: with enough primary samples the median offset is taken inside the primary only, and backups fill the gap only when short, so backup drift no longer pollutes the primary record; auto-sync became a shared cancellable job, repeated actions no longer stack requests, and the Doze alarm is cancelled when turned off",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "中英双语补齐：强调色、色彩风格、移动位置、明暗自适应等选项改用字符串资源，英文界面不再出现中文",
                "Completed the Chinese and English strings: accent colors, color styles, move position and adaptive theme now use string resources, so the English UI no longer shows Chinese",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "事件编辑弹窗改用配置感知的资源读取，切换语言后不再显示旧文本；显示页三个开关恢复开关样式",
                "The event editor reads resources in a configuration-aware way, so switching language no longer shows stale text, and the three switches on the display page use switch styling again",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "关于页重做：标准大标题上滑折叠居中、标题随滚动渐显，Hero 紧贴顶栏留白，列表行底色与内边距对齐上游；logo 统一使用应用自身图标；恢复「检查更新」入口，位置紧跟 GitHub 项目链接下方",
                "The About page is reworked: a standard large title that collapses and centers on scroll with a fading title, the hero sitting right under the top bar's gap, and list rows aligned to upstream colors and insets; the logo uses the app's own icon, and the Check for updates entry is back right below the GitHub link",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "启动浮钮抽为唯一实现：首页实钮与「启动浮钮」页预览共用形状、底色与图标色，两种界面风格只在最外层分叉",
                "The launch button is a single implementation: the home button and the preview on its page share shape, background and icon color, diverging only at the outermost layer per UI style",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "分段卡片与设置行统一：首行上圆角、末行下圆角、行间细缝，标题字重与行内边距对齐上游；两套风格的卡片、顶栏、底栏配色各自归一，不再混色",
                "Segmented cards and setting rows are unified: rounded top and bottom ends, thin gaps between rows, aligned title weight and padding; cards, top bars and navigation bars of both styles now use their own palettes without mixing",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "只在可见时刷新：离开时间页后停止逐帧刷新，返回时先对齐一次；配色与字体取值按主题缓存，悬浮窗滑块增加 120ms 防抖，切换风格后重建顶栏与滚动状态",
                "Refresh only when visible: per-frame updates stop after leaving the time page and realign once on return; colors and type are cached per theme, overlay sliders debounce by 120ms, and the top bar and scroll state are rebuilt after a style switch",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "清理工程告警、重复与未引用图标资源，lintDebug 零报错",
                "Cleaned up build warnings and duplicated or unused icon resources; lintDebug now reports no issues",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "古诗词开关归入设置页数据组；Material 3 模式不再显示 Miuix 专属的底栏调节项",
                "The poetry toggle moved into the settings data group, and Material 3 no longer shows Miuix-only navigation bar options",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "版本号显示统一为 V×.× 格式",
                "Version numbers are displayed consistently as Vx.x",
            ),
        )
    ),
    ChangelogVersion(
        "1.80", "2026-12-13", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "桌面图标换新 logo：秒表轮廓 + 斜向指针的极简单线图形",
                "New launcher logo: a minimal single-line stopwatch with a diagonal hand",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "桌面图标支持莫奈配色：低版本浅灰底 #FFF2F3F6 + 深灰蓝描边 #FF2B3346，Android 12+ 底色跟随壁纸取色、前景固定 #FF1A1D24；不设 monochrome 图层，前景为独立位图 ic_launcher_fg",
                "Material You launcher colors: light gray background #FFF2F3F6 with dark blue-gray strokes #FF2B3346 on older Android; on Android 12+ the background follows wallpaper colors while the foreground stays #FF1A1D24; no monochrome layer, the foreground is a standalone bitmap ic_launcher_fg",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "Doze 深度休眠下自动同步失效：增加 setAndAllowWhileIdle 闹钟兜底，进程被杀或长时间休眠后仍能补一次校时，与亮屏补同步互不重复",
                "Auto-sync stalled in deep Doze: added a setAndAllowWhileIdle alarm fallback so a sync still lands after the process is killed or the device sleeps for hours, without duplicating the existing screen-on path",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "应用内更新包新增 SHA-256 完整性校验（Release 附件提供 digest 时启用），配合 50MB 上限与 Content-Length 检查，截断或篡改的包落盘即拦截",
                "In-app update packages now get a SHA-256 integrity check enabled when the release asset provides a digest, alongside the 50MB cap and Content-Length check, so truncated or tampered downloads are rejected as soon as they hit disk",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "NTP 备用源样本单独记账，校准结果只写入实际命中的服务器；主源样本充足时不混用备用源",
                "Backup NTP samples are tracked separately and calibration is written to the server that actually answered; backups are not mixed in while the primary source has enough samples",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "悬浮窗毫秒刷新改用 Choreographer 对齐 vsync，替代固定 postDelayed(16ms)，高刷屏更连贯且不空转耗电",
                "Overlay millisecond refresh now uses Choreographer against real vsync instead of a fixed postDelayed(16ms): smoother on high-refresh displays and no idle spinning between frames",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间格式化由全局同步 LRU 改为 ThreadLocal 实例，逐帧刷新不再争锁",
                "Time formatting moved from a globally synchronized LRU cache to ThreadLocal instances so per-frame refresh no longer contends on one lock",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "NTP 单轮 5 次采样复用同一 socket 与轻量 Random，省去反复建链和 SecureRandom 首次阻塞",
                "The five samples of an NTP round share one socket and a lightweight Random, avoiding repeated connection setup and the first-call block of SecureRandom",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "自定义源正则编译结果缓存，不再每次采样重新编译",
                "Compiled regexes for custom sources are cached instead of being rebuilt on every sample",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "应用包名变更为 com.preciseclock.lh（applicationId / namespace / package / FileProvider authority / ProGuard 规则同步）；按新应用安装，旧数据需备份导出后导入",
                "Package renamed to com.preciseclock.lh, with applicationId, namespace, package, FileProvider authority and ProGuard rules updated together; it installs as a new app, so back up and re-import old data",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "Miuix 升级到 0.9.5-rc06，7 个构件共用同一版本",
                "Miuix upgraded to 0.9.5-rc06, with all seven artifacts on one version line",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "ProGuard 规则清理旧包名遗留，避免序列化类被误裁剪",
                "ProGuard rules had leftover old package names removed so serialization classes are not stripped by mistake",
            ),
        )
    ),
    ChangelogVersion(
        "1.72", "2026-12-10", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "悬浮窗新增米粒大小的校时状态点：校时中白色闪烁、失败红、过期黄，正常时完全隐藏，不出文字、不挡毫秒读数",
                "A grain-sized sync status dot in the overlay: blinking white while syncing, red on failure, yellow when stale, fully hidden when healthy, with no text and no interference with the milliseconds",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "接入系统「应用 → 语言」（localeConfig）：站内切换语言同步写回系统；系统内显式选择优先，未设置时不影响站内原有选择",
                "System per-app language support via localeConfig: switching language in the app writes back to the system, while an explicit system choice takes precedence; leaving it unset keeps the in-app choice",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "校时链路纯逻辑抽到 SyncSupport，补充 NTP 回包校验、限量读取、校准时效与闹钟清单编码等回归测试",
                "Time-sync logic moved into SyncSupport, with regression tests for NTP reply validation, bounded reads, calibration age and alarm list encoding",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "校时不再采信来源不符或过时的回包：请求携带一次性标识（nonce），服务器须原样回显，并核对来源地址与端口",
                "Time sync no longer trusts replies from the wrong source or a stale request: each request carries a one-time nonce the server must echo back, and the source address and port are verified",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "「立即同步」与后台自动同步改为串行执行，并发不再互相覆盖偏移；非当前时间源的失败不再写进首页状态行",
                "Manual sync and background auto-sync now run serially, so concurrent runs no longer overwrite each other's offset; a failure from a non-selected source no longer lands in the home status line",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修正「时间偏快」：补偿重复叠加导致 HTTP 源快约 rtt/2，且往返延迟把网页下载耗时也算进去；改为收到响应头时打点、补偿只叠一次，实测偏差由约 88ms 降到约 25ms",
                "Fixed the fast clock: double-applied compensation made HTTP sources run about rtt/2 ahead and the round trip also counted page download time; the timestamp is now taken when response headers arrive and compensation applies once, cutting the measured error from about 88ms to about 25ms",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "旧版本校准数据按格式标记自动迁移，升级后不再沿用含旧补偿的偏移；启动末尾补读设置并重建锚点，首帧不会显示未补偿的时间",
                "Old calibration data migrates automatically by format marker so upgrades no longer reuse offsets that carry the old compensation; settings are re-read at the end of startup and the anchor rebuilt, so the first frame never shows uncompensated time",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "切换时间源时重建时间基准，新源不再沿用旧源校准；系统自动校时、手动改时或切时区时不重建锚点，跳变不计入显示时间",
                "Switching time sources now rebuilds the time base so the new source no longer inherits the old calibration, while automatic or manual clock changes and time zone switches no longer rebuild the anchor, keeping the jump out of the displayed time",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "时间基准改为单一不可变对象原子替换，并发读取不再拿到撕裂的锚点",
                "The time base is now a single immutable object swapped atomically, so concurrent reads can no longer see a torn anchor",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "删除事件后其已排定的闹钟被真正取消；「稍后提醒」响完即从已排清单移除",
                "Deleting an event now really cancels its scheduled alarm, and snoozed reminders leave the scheduled list once they fire",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "首页时差恢复老版本口径，显示实际生效的总校正量（offsetMs + extraMs），不再出现数值由负变正",
                "The home offset readout returns to the old convention and shows the total compensation actually applied (offsetMs + extraMs) instead of flipping from negative to positive",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复 release 构建的 UseKtx 硬错误，发布包可正常出包",
                "Fixed the UseKtx hard error in release builds so the signed package can be produced",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "校时改为两阶段：打开悬浮窗先采 1 次立即生效，后台再做 5 次精修；30 秒内重复开关不重复校时",
                "Syncing is now two-stage: one sample takes effect immediately when the overlay opens, then five refinement samples run in the background; toggling again within 30 seconds skips resyncing",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "同步改为 5 次采样，降低单次网络排队偏差；NTP 主源有效样本不足时才用备用源补齐",
                "Sync now takes five samples to reduce one-off network queuing error; backup sources only fill in when the primary NTP source has too few valid samples",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "网络校准后改用单调时钟向前走，显示不再跳变；悬浮窗与超级岛按校正时间对齐整秒边界，不再提前或滞后跳秒",
                "After network calibration the clock advances on a monotonic basis so the display stops jumping, and the overlay and island align second boundaries to corrected time instead of ticking early or late",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "毫秒固定 16ms 节拍刷新，不再跟随屏幕逐帧，高刷屏上数字不闪；一次刷新只取一次校正时间，主文本、事件判断与倒计时同源，毫秒位不再与事件状态错位",
                "Milliseconds refresh on a fixed 16ms tick instead of per screen frame, so digits stop flickering on high-refresh displays; each refresh reads the corrected time once, so the main text, event checks and countdown share one instant and the milliseconds no longer drift out of step with event state",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "「显示来源名」与「显示 RTT」默认关闭，悬浮窗只显示时间，抢购时视野不被「拼多多 85ms」占用，需要时在「显示」页打开",
                "Show source name and Show RTT are now off by default so the overlay shows only the time; turn them back on in the Display page when needed",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "校时状态点前移到副行（网络延迟）之后，阅读顺序更自然；副行隐藏时状态点一并隐藏",
                "The sync status dot moved behind the latency subline for a more natural reading order, and hides together with that subline",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源列表标注精度：只靠 Date 头取时的源标为「秒级精度」，避免误当毫秒级；这类源不再读取响应体",
                "The source list now marks precision: sources that only read the Date header are labelled second-level to avoid being mistaken for millisecond sources, and those sources skip reading the response body",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "校时响应边读边截断至 4096 字符，不再先把整页读进内存；首页在偏移超过 6 小时未更新时以琥珀色提示重新同步，从未校准的源提示当前显示系统时间",
                "Time-sync responses are streamed and truncated at 4096 characters instead of being fully loaded into memory; the home page warns in amber when the offset is older than six hours and notes when an uncalibrated source means system time is shown",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "诊断日志增加校准龄期与过期标记；超级岛「实现方式」去掉重复副标题与长说明，选项精简为「MIUI 原生 / HyperIsland 模块」",
                "Diagnostics now record calibration age and staleness; the island Implementation setting drops its duplicate subtitle and long description, with the options reduced to MIUI native and HyperIsland module",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "去掉采样波动小字与「同步中」的采样说明，后台仍做 5 次采样，界面只留必要信息",
                "Removed the sample-variance footnote and the syncing sample hint; five samples still run in the background while the UI keeps only what matters",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "移除 materialIconsExtended 依赖，仅用到的 4 个字形改为自绘矢量图标；精简 R8 规则，只保留序列化器入口，依赖版本集中到 gradle/libs.versions.toml",
                "Dropped the materialIconsExtended dependency and redrew its four glyphs as vectors; R8 rules keep only the serializer entry and dependency versions now live in gradle/libs.versions.toml",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "密钥库路径解析加固，仓库根目录或 app 目录都能找到配置；应用内更新日志只保留最近 12 个版本，完整历史以仓库 CHANGELOG.md 为准",
                "Keystore path resolution is more forgiving, finding the config at the repository root or in the app directory; the in-app changelog keeps only the latest 12 versions, with the full history in CHANGELOG.md",
            ),
        ),
    ),
    ChangelogVersion(
        "1.71", "2026-12-09", listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "校时不再采信来源不符或过时的回包：请求携带一次性标识（nonce），服务器须原样回显，并核对来源地址与端口；此前仅比对地址，超时后迟到的旧回包可能被当作本次结果",
                "Time sync no longer trusts replies from the wrong source or from a stale request: each request carries a one-time nonce the server must echo back, and the source address and port are checked; previously only the address was compared, so a late reply from an earlier request could be taken as the current result",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "「立即同步」与后台自动同步改为串行执行，并发请求不再互相覆盖偏移；非当前时间源的同步失败不再写入首页状态行",
                "Manual sync and background auto-sync now run serially, so concurrent requests no longer overwrite each other's offset; a failed sync from a non-selected source no longer writes into the home status line",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "删除事件后其已排定的闹钟会被真正取消：此前闹钟身份由事件 id 派生，事件删除后不在遍历范围内，到点仍会触发一次并拉起进程",
                "Deleting an event now actually cancels its scheduled alarm: the alarm identity was derived from the event id, so once the event was gone it fell outside the traversal and still fired once at the due time, waking the process",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "「稍后提醒」触发后从已排清单中移除，不再长期保留",
                "Snoozed reminders leave the scheduled list once they fire instead of lingering",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "校时响应边读边截断至 4096 字符，不再先将整页响应读入内存；首页偏移超过 6 小时未更新时以琥珀色提示重新同步，从未校准的源提示当前显示的是系统时间；诊断日志增加校准龄期与过期标记",
                "Time-sync responses are streamed and truncated at 4096 characters instead of being fully loaded into memory; the home page warns in amber when the offset is older than 6 hours and notes when an uncalibrated source means system time is shown; diagnostics now record calibration age and staleness",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "接入系统「应用 → 语言」：站内切换语言同步写回系统，系统内显式选择优先；校时纯逻辑抽到 SyncSupport 并补充回归测试，用例数增至 74",
                "System per-app language support: switching language in the app writes back to the system, while an explicit system choice takes precedence; time-sync pure logic moved into SyncSupport with regression tests, bringing the suite to 74 cases",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "依赖版本集中到 gradle/libs.versions.toml，移除 materialIconsExtended（4 个字形改为自绘矢量），R8 规则只保留序列化器入口",
                "Dependency versions moved into gradle/libs.versions.toml, materialIconsExtended dropped (its four glyphs are now hand-drawn vectors), and R8 rules keep only the serializer entry",
            ),
        )
    ),
    ChangelogVersion(
        "1.70", "2026-12-09", listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "校时可靠性增强：HTTP 与 SNTP 的 RTT/超时改用 SystemClock.elapsedRealtime() 单调时钟，墙上时间只用于算偏移，避免用户改时间或系统自动校时把 RTT 变成负数或异常大；SNTP 响应校验长度、来源地址、LI、版本、模式与层级，拒绝负 RTT 与超出阈值的异常结果",
                "More reliable time sync: HTTP and SNTP RTT/timeout now use the monotonic SystemClock.elapsedRealtime(), wall time only feeds the offset calculation, so a user or system clock change can no longer turn RTT negative or wildly large; SNTP responses are checked for length, source address, LI, version, mode and stratum, and negative RTT or out-of-range results are rejected",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "悬浮窗流光重做为主边框稳定单色、局部窄幅高光沿真实圆角矩形路径移动：新增主/辅两层移动光带与辉光层，圆角与直线段速度一致；动画降至 30 FPS，离屏辉光 15 FPS 更新并复用上一帧纹理，窗口不可见、隐藏或视图脱离时停动画并回收 Bitmap",
                "The overlay flow light was rebuilt: a stable single-color main border with narrow highlight sweeps along the real rounded-rect path, a secondary reverse sweep and a glow layer on top, with matching speed on corners and straight segments; animation drops to 30 FPS, the offscreen glow updates at 15 FPS reusing the previous frame texture, and animations stop with bitmaps recycled when the window is hidden or the view detaches",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "超级岛推送链路重写：秒级刷新从主线程移到独立 HandlerThread，push 加锁保护并发；整秒边界前 260ms 提前推送对齐真实时间；服务存活改用 getRunningServices() 实时查询，替代假的静态布尔；事件新增/激活/编辑/删除后立即刷新或拉起岛；MainActivity.onStop 加延迟兜底重推，启动浮钮先在前台拉起岛服务再退后台",
                "The island push pipeline was rewritten: second-level ticks move off the main thread to a dedicated HandlerThread with locking around push(); a 260ms lead before the whole-second boundary keeps the displayed second aligned; liveness is queried live via getRunningServices() instead of a fake static boolean; events refresh or start the island immediately after add/activate/edit/delete, onStop adds a delayed fallback repush, and the FAB starts the service in foreground before going to background",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "事件倒计时上岛拆成两个独立文本位：左侧事件名（contentTitle/title），右侧倒计时（contentText/shortCriticalText）；普通时间模式左侧为时间源名或自定义文字，右侧为时间；事件变更主动刷新岛",
                "Countdown events now use two separate island slots: event name on the left (contentTitle/title), countdown on the right (contentText/shortCriticalText); in normal time mode the left shows the source name or custom text and the right the time; the island refreshes immediately on event changes",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "超级岛页面新增「实现方式」选择：原生（MIUI 焦点通知）/ HyperIsland 接管；islandMode 纳入备份导出与恢复，通知写入对应标记字段",
                "The island page adds an Implementation choice: native (MIUI promoted notification) or HyperIsland takeover; islandMode travels with backup export/restore and the notification carries the corresponding marker",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "恢复「自定义通知内容」：自定义左侧文字与右侧格式重新参与岛渲染；自定义只作用于普通时间，事件倒计时仍优先显示事件名与倒计时",
                "Custom notification content is restored: the custom left text and right pattern feed back into island rendering; customization applies only to normal time, while a countdown event still shows its name and remaining time first",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "新增统一运行状态 RuntimeState：记录应用可见性、悬浮窗存活/可见、岛存活/可见与自动同步开关，接入悬浮窗、岛、主页面与自动同步链路",
                "A unified RuntimeState records app visibility, overlay alive/visible, island alive/visible and auto-sync enabled, wired into the overlay, island, main activity and sync chain",
            ),
        )
    ),
    ChangelogVersion(
        "1.60", "2026-12-07", listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复开启超级岛后启动即闪退：前台服务改为在 onCreate 第一时刻就挂起前台通知，并且只在应用可见时启动；切前后台不再反复停起服务",
                "Fix the launch crash after enabling the island: the foreground notification is now posted at the very start of onCreate, the service is only started while the app is visible, and it no longer stops and restarts when switching apps",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "崩溃日志页按 Miuix 规范重做：玻璃毛玻璃大标题顶栏 + 可返回，日志位置与日志内容各占一张卡片，日志卡高度固定、卡内独立滚动（不用再一路滑到底找按钮），底部主题色按钮；Compose 起不来时自动退回纯系统控件版",
                "The crash log page follows the Miuix spec: frosted-glass large-title top bar with back, separate cards for log location and content, themed buttons at the bottom; it falls back to the plain system-view version if Compose cannot render",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "岛图标连续渲染失败 3 次自动退回内置资源图标，换图或换类型后自动复位；解码出的中间位图用完即回收；岛刷新对齐整秒；崩溃日志单份封顶 256 KB，历史只保留最近 3 条",
                "After 3 consecutive icon render failures the island falls back to the built-in resource icon and resets when the icon changes; intermediate decoded bitmaps are recycled immediately; island ticks align to whole seconds; each crash log is capped at 256 KB and the history keeps only the latest 3",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "崩溃日志入口收进「关于 → 发送日志」弹窗，不再占用第二个桌面图标；开机或应用更新后，若悬浮窗 / 岛仍开着，发一条低优先级提示通知，点进应用即可恢复",
                "The crash log entry moves into the About → Send log dialog and no longer takes a second launcher icon; after boot or an app update, a low-priority notice is posted when the overlay or island is still enabled, and tapping it opens the app to restore",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "超级岛改为推广常驻通知方案：图标直接作为通知 smallIcon，配合 promoted ongoing 与 shortCriticalText 参数交给系统收进状态栏胶囊；不再经第三方模块代发，刷新链路更短",
                "The island is rebuilt on the promoted ongoing notification approach: the icon becomes the notification smallIcon, and promoted ongoing plus shortCriticalText extras let the system place it in the status-bar capsule; it no longer relies on a third-party module to forward it",
            ),
            ChangelogEntry(
                ChangelogCategory.Removed,
                "移除 HyperIsland ToolKit 依赖与 focus.param 自定义布局链路，设置页去掉「原生上岛」开关；旧备份里的该开关仅保留兼容，不再参与运行",
                "Remove the HyperIsland ToolKit dependency and the focus.param custom-layout pipeline; the Native Island toggle is dropped from settings. The old backup key stays only for compatibility and no longer affects runtime",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "悬浮窗在应用内被收起期间不再按毫秒频率重绘时间，只保留低频挂载兜底；退到后台后再恢复毫秒刷新，减少不可见状态下的空耗",
                "When the overlay is hidden inside the app it no longer repaints the time at millisecond cadence, keeping only a low-frequency mount check; millisecond refresh resumes once it goes to the background, reducing idle waste",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "桌面应用图标整体放大 10%，图案居中不变，五个密度与单色图标同步调整，仍在自适应图标安全区内不被裁切",
                "The launcher glyph is enlarged by 10% and kept centered; all densities and the monochrome icon are updated together and stay inside the adaptive-icon safe zone",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "状态改用浮点 / 整型专用状态包装，消除装箱分配；lint 提示清零",
                "States now use dedicated float / int state wrappers to avoid boxing allocation; lint hints are cleared",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "补充时间格式化、倒计时文案、服务端时间戳换算与自定义源校验归一化等纯逻辑单测，测试用例增至 50 例",
                "Add unit tests for time formatting, countdown text, timestamp normalization and custom-source validation; the suite grows to 50 cases",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "首页启动浮钮形状完全自定义：圆角 0%–50% 连续可调，另加「横向拉伸」可拉成扁长胶囊，「图标大小」单独可调",
                "The home launch button shape is now fully customizable: corner radius from 0% to 50%, a Horizontal Stretch option for a wide pill, and a separate Icon Size control",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "超级岛新增「岛图标大小」可调（12–28dp），自定义左侧文字过长时自动省略，右侧时间不会被挤掉",
                "New adjustable island icon size (12–28dp); overly long custom left text is now ellipsized so the time on the right is never squeezed",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "启动浮钮、悬浮窗外观、超级岛三个页面顶部都加了独立预览区：样式、配色、字号、字体、圆角、图标等改哪项都即时生效，不用退回首页或真机验证",
                "A dedicated preview card now sits at the top of the launch button, overlay appearance and island pages; style, colors, size, font, corners and icon update instantly as you change them",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "同步失败原因细分出连接超时与无网络两类；上次同步时间跨天时补显示月日",
                "Sync failures are split into connection timeout and no-network cases; the last-sync time shows the date when it is not today",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "后台保活引导文案细化：区分息屏、省电模式被杀的场景，并提示部分机型需放开后台运行限制",
                "Clarify the background guidance: distinguish screen-off and battery-saver kills, and note that some devices require lifting the background restriction",
            ),
        )
    ),
    ChangelogVersion(
        "1.54", "2026-12-06", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "悬浮窗外观新增「毫秒颜色」与「副行颜色」两项独立配色：小数点后的毫秒段可单独着色，默认蓝色高亮；时间源与延迟小字可单独设色，默认跟随文字颜色并降透明度",
                "The overlay appearance adds separate Millis Color and Sub-line Color options: the millisecond part after the dot can be tinted on its own, blue by default; the source and delay text can be colored independently, following the text color with reduced opacity by default",
            ),
        )
    ),
    ChangelogVersion(
        "1.53", "2026-12-06", listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "「支持作者」入口改为赞赏弹窗：标题「给开发者回回血(｡•ω•｡)」、说明「感谢您的支持」，居中展示裁剪后的赞赏码，底部「好的」关闭",
                "The support entry now opens an appreciate dialog: a heading, a thank-you note, a centered cropped appreciate code, and an OK button to close",
            ),
            ChangelogEntry(
                ChangelogCategory.Removed,
                "移除旧的微信 / 支付宝本地生成二维码卡片，以及只用于编码的 ZXing 依赖",
                "Drop the old locally generated WeChat/Alipay QR cards and the ZXing dependency used only for encoding",
            ),
        )
    ),
    ChangelogVersion(
        "1.52", "2026-12-06", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "首次启动引导的「选择展示方式」页新增「首页启动浮钮」开关：引导里即可决定是否保留首页右下角的玻璃启动钮，默认开启；该开关与悬浮窗 / 超级岛 / 两者都要三个互斥选项互不干扰",
                "The display-mode step of the first-launch tour adds a Home-page launch button switch: decide right in the tour whether to keep the glass button at the bottom right, on by default; it works independently of the floating window / super island / both choices",
            ),
        )
    ),
    // 更早的版本不在应用内重复维护：完整历史以仓库根的 CHANGELOG.md 为准，
    // 两端各写一份只会在发版时漏改其中一边。
)

/**
 * 应用内列表结尾的说明：历史被裁剪过，完整记录在仓库文件里。
 * 单独放常量而不是塞进某个版本块，是因为它不属于任何一次发布。
 */
const val CHANGELOG_EARLIER_ZH =
    "更早的版本记录见仓库 CHANGELOG.md，应用内只保留最近 12 个版本。"
const val CHANGELOG_EARLIER_EN =
    "Older releases are listed in CHANGELOG.md in the repository; this app keeps the latest 12."
