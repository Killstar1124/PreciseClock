package com.eta.preciseclock.data

import com.eta.preciseclock.R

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
    ChangelogVersion(
        "1.51", "2026-12-06", listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "各页面按语义重排：显示页把悬浮窗/超级岛/浮钮并为「显示方式」一组，其下依次是显示内容、屏幕、后台保活；时间源并入「操作」组；悬浮窗页的权限行移到启用开关正下方；超级岛页把单行分组合并为一组",
                "Pages regrouped by meaning: the Display page folds window, island and button into one Display Mode group, followed by content, screen and background survival; the time source joins the Actions group; the overlay permission row sits right under its enable switch; the island page merges its single-row groups",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "设置页外观组把语言移到壁纸之后（主题、Mount、壁纸、语言、缩放），缩放滑杆去掉档位圆点；关于页拆成「项目」与「支持与反馈」两组",
                "In Settings the language row follows the wallpaper row (theme, Mount, wallpaper, language, scale) and the scale slider loses its tick dots; the About page splits into Project and Support & Feedback groups",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "浮钮页图标语义修正（样式→字形、颜色→调色板），液态玻璃开关在浮钮隐藏时一并变灰；首页浮钮与「操作」组那一行改用同一套开关逻辑，行为完全一致",
                "Button page icons now match their rows (style uses the type glyph, color the palette) and the glass switch greys out while the button is hidden; the home FAB and the Actions row now share one toggle implementation, so they behave identically",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "文案订正：引导页补上浮钮说明，「启动时自动检查更新」写明冷启动检查一次、手动检查仍可随时进行，浮钮开关的说明句与当前行为对齐",
                "Copy fixes: the tour mentions the launch button, Check for Updates on Launch states it runs once per cold launch with manual checks still available, and the button toggle descriptions match actual behaviour",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "代码质量：SharedPreferences 全部改用 KTX 写法、资源引用改 toUri/createBitmap、静态上下文加注说明、重复的开关逻辑收敛为一处，lint 告警清零并在构建中开启告警即失败",
                "Code quality: SharedPreferences writes and URI/bitmap helpers now use the KTX forms, static context fields are documented, duplicated toggle logic is unified, and lint is warning-free with warnings failing the build",
            ),
        )
    ),
    ChangelogVersion(
        "1.50", "2026-12-06", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "首页右下角液态玻璃启动浮钮：点击开窗并退出应用；悬浮窗运行中再点即关闭并留在应用内；长按直接进入外观与样式页；显示页新增「启动浮钮」二级页，可调显示/隐藏、钮身形状、尺寸与靠边距离；关掉浮钮后首页「操作」组恢复「开启悬浮窗」入口；另可自定义图标样式、图标颜色、不透明度与液态玻璃材质",
                "A liquid-glass launch FAB at the bottom-right of the home page: tap to open the window and leave the app; tap again while running to close it and stay in the app; long-press opens the Appearance page; a Launch Button page on the Display page tunes visibility, shape, size and edge distance; with the button off the home page falls back to a Start Floating Clock row under Actions, plus custom icon style, icon color, opacity and glass material",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "悬浮窗前后台可见性自动同步：回到应用自动收起、退到后台自动恢复；隐身窗口整块触摸穿透，不再挡住首页按钮",
                "The floating window shows/hides with foreground and background: it collapses on app entry and restores in background; the hidden window passes touches through, so it no longer blocks the home button",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "显示页新增「后台保活」组，提供电池优化白名单与自启动入口，首页在未加白名单时给出可点提示；前后台闸门检查改为事件驱动，兜底核对降频，减少无谓耗电",
                "A Background group on the Display page offers battery whitelist and autostart shortcuts, and the home page hints when the app is not whitelisted; foreground/background gating is event-driven with a lower-frequency fallback check to save power",
            ),
        )
    ),
    ChangelogVersion(
        "1.42", "2026-12-04", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "首次启动引导：六步分步介绍应用，依次完成隐私同意、权限检查、展示方式与外观选择；关于页可随时重新查看",
                "Onboarding tour on first launch: six steps covering privacy consent, permissions, display mode and appearance; replayable any time from the About page",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "引导内可直接选择悬浮窗 / 超级岛 / 两者并存，以及三种胶囊样式与外圈光效开关，选择即时生效",
                "Choose between floating window, super island or both, and pick one of three capsule styles and the glow toggle right in the tour; the choice applies immediately",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "引导页支持左右滑动翻页，中间页淡入；按钮按下微缩、可用状态渐亮，结束时整体上浮淡出",
                "The tour supports swipe navigation, middle pages fade in; buttons press down slightly and brighten when enabled, and the whole tour lifts and fades out at the end",
            ),
        )
    ),
    ChangelogVersion(
        "1.41", "2026-12-04", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "悬浮窗外圈动态流光边：沿胶囊圆角轮廓连续跑动的光带，支持单色与多色环绕渐变，可在「外观与样式」页开关",
                "An animated light border that runs continuously along the capsule's rounded outline, supporting a single color or a multi-color sweeping gradient; toggle it on the Appearance page",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "外圈柔光晕：流光轮廓外贴边一圈同色高斯柔光，扩散范围由「光晕范围」滑杆控制，0 为只留描边无光晕",
                "A soft halo hugs the outside of the light border in the same color with a Gaussian blur; the spread is controlled by the Halo range slider, and 0 leaves only the stroke",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "光效颜色取色器：单色取色与多色混色分段选择，自定义颜色可加入混色，混色随流光绕边渐变",
                "A color picker for the light effect: single-color and multi-color mix modes, custom colors can be added to the mix, and the mix sweeps around the border with the flow",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "流光速度滑杆：调节亮点绕胶囊边缘跑动的快慢",
                "A flow-speed slider that adjusts how fast the highlight travels around the capsule edge",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "崩溃记录弹窗新增「发送」按钮，可直接通过系统分享把崩溃栈发给他人",
                "The crash dialog now has a Share button to hand the crash stack off through the system share sheet",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复流光与柔晕在圆角端部被窗口表面裁成平口的问题：窗口测量与布局纳入外圈预留边距，端处跟随圆弧不被裁切",
                "Fixed the flow and halo being clipped into a flat edge at the rounded ends: window measurement and layout now reserve outer padding, so ends follow the arc instead of being cut off",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复柔晕在圆角角部堆出矩形直边雾、上下偏淡、端处堆厚与层叠台阶的问题：柔晕路径随本体圆角外扩，四周等厚",
                "Fixed rectangular haze piled at the rounded corners, uneven top/bottom glow, thick ends and layered steps: the halo path expands with the body radius and stays even on all sides",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复光效开启时本体背景与流光层重复描边导致边框偏厚的问题：光效开启时本体不再单独描边，描边统一交给流光层",
                "Fixed a doubled stroke (body background plus flow layer) making the border too thick: with the light effect on, the body no longer strokes separately, and the stroke is owned by the flow layer",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复取色器指示点位移、胶囊遮挡取色弹窗等交互问题",
                "Fixed color-picker indicator offset and the capsule covering the picker dialog",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "柔晕改为在离屏位图上做软件高斯模糊后贴回硬件画布，绕开悬浮窗软件层合成的兼容问题；位图创建失败自动回退多层描边兜底，光效不消失",
                "The halo is blurred in software on an offscreen bitmap and composited back to the hardware canvas, avoiding the overlay software-layer compatibility issue; if the bitmap cannot be created, a multi-stroke fallback keeps the glow visible",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "亮色光效按相对亮度自动压暗，避免在浅背景上过于抢眼；锁定或半透明胶囊时光效同步压暗",
                "Bright colors are dimmed by relative luminance so they do not overpower a light background; the glow also dims together with a locked or semi-transparent capsule",
            ),
        )
    ),
    ChangelogVersion(
        "1.40", "2026-12-03", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "事件到点提醒支持稍后再来 5 / 10 / 30 分钟，可设置提醒提前量；多条事件各排一颗独立闹钟，通知互不覆盖，点击通知定位到对应事件",
                "Event reminders support snoozing for 5 / 10 / 30 minutes, with a configurable lead time; each event schedules its own alarm, notifications no longer overwrite each other, and tapping a notification opens that event",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "「恢复默认设置」现在一并清空事件、各源校准记录与自定义时间源（含排列顺序与隐藏集），撤掉已排闹钟并清理字体、岛图标、更新包等残留文件；操作前二次确认，不可撤销",
                "“Reset to defaults” now also clears events, per-source calibration and custom time sources (including order and hidden set), cancels scheduled alarms and removes leftover fonts, island icons and downloaded updates; the destructive action asks for confirmation first",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "更新日志支持英文界面：条目随当前应用语言切换中文 / 英文",
                "The in-app changelog is bilingual: entries switch between Chinese and English with the app language",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "新增核心逻辑单元测试（事件归一化、时间源选择、更新包版本比对等），单测与 lint 作为发版 CI 关卡",
                "Added unit tests for core logic (event normalization, source selection, update version comparison, etc.); unit tests and lint gate every release on CI",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复进程被杀后提醒链路中断、闹钟不触发的问题：开机、应用重装或系统时间变更后自动恢复排程；精确闹钟与电池优化受限时给出权限引导",
                "Fixed the reminder chain breaking and alarms not firing after the process was killed: schedules are restored automatically after boot, reinstall or time changes; permission guidance appears when exact alarms or battery exemption are restricted",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复备份导入后时间源选择与校准补偿不立即生效的问题；导入与启动加载共用同一套归一化校验",
                "Fixed the selected source and calibration not taking effect right after backup restore; import now shares the same normalization and validation path as startup loading",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复岛图标换图或换机后仍显示旧图、解码失败被长期缓存的问题：图标按文件指纹缓存，缺失或空文件不长期缓存，文件补回后自动重解码；导入失败不再保留旧机绝对路径",
                "Fixed stale island icons after switching images or moving to a new device, and failed decodes being cached forever: icons are cached by file fingerprint, missing or empty files are not cached long-term, and a restored file triggers automatic re-decoding; a failed import no longer keeps the old device's absolute path",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复稍后提醒与到点通知身份不唯一、可能互相碰撞的问题：意图携带事件标识 data Uri，通知 id 去重",
                "Fixed snooze and due-time notifications sharing non-unique identities and potentially colliding: intents carry an event identifier in their data Uri, and notification ids are deduplicated",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复自动同步重入被记为一次成功、失败退避被误清零的问题；同步失败按网络、超时、响应异常三态归类",
                "Fixed concurrent sync re-entry being counted as a success and failure backoff being reset incorrectly; sync failures are classified into network, timeout and bad-response states",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复坏备份写坏当前配置：自定义源 URL、id、坐标与字体文件名钳制校验，事件目标时刻与年份范围做合法性检查，空 JSON 判为导入失败",
                "Fixed corrupt backups damaging the current configuration: custom source URL, id, coordinates and font file names are clamped and validated, event target time and year range are checked, and an empty JSON is rejected as an import failure",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复过去时刻的一次性事件被保存、事件保留亚秒毫秒导致到点判断偏差的问题",
                "Fixed one-off events in the past being saved, and sub-second milliseconds being kept and skewing the due-time judgment",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复悬浮窗关闭后 ✕ 残留、位置拖动越界、重置位置或导入坐标对已在运行的悬浮窗不生效等显示与交互问题",
                "Fixed visible and interaction issues: lingering ✕ after closing the overlay, dragging out of bounds, and reset or imported coordinates not applying to a running overlay",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复英文环境下日历与月份等日期文案仍硬编码中文的问题；语言切换隔离为局部作用域，不再污染全局",
                "Fixed date copy such as months staying hard-coded Chinese in English mode; language switching is now isolated to local scope and no longer leaks globally",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复更新包下载缺少大小校验、版本比较不识别预发布后缀、更新说明被代理截断、安装包与本机签名不一致仍可安装等更新链路问题",
                "Fixed update-pipeline issues: missing download size check, prerelease suffixes not recognized in version comparison, release notes truncated by proxies, and APKs with an incompatible signature still being installable",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复字体换名后旧文件残留、删除自定义源未清其校准记录、HTTP 连接未释放、格式化器无限缓存等资源与稳定性问题",
                "Fixed resource and stability issues: old font files left behind after rename, calibration records kept after deleting a custom source, HTTP connections not released, and an unbounded formatter cache",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "校准表改为并发安全结构；同步失败指数退避重试；倒计时进行时悬浮窗与超级岛降频刷新；时间格式化器做小容量 LRU 复用",
                "Calibration tables are now concurrency-safe; sync failures retry with exponential backoff; overlay and island tick slower during an active countdown; time formatters reuse a small LRU cache",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "内置时间源支持隐藏，隐藏状态随备份走；自定义源使用 UUID 标识并去重；事件删除加二次确认，剪贴板导入给出真实成功 / 失败回执，日志保存失败有明确提示",
                "Built-in sources can be hidden and the hidden state travels with backups; custom sources use UUID ids with deduplication; deleting an event asks for confirmation, clipboard import reports a real success/failure result, and failed log saves give a clear message",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "诊断日志弹窗汇总版本、机型与崩溃记录，可保存为文件或通过系统分享发送；miuix 组件库升级到 0.9.5-rc04",
                "The diagnostic log dialog gathers version, device model and crash records, savable to a file or shared via the system sheet; the miuix component library was upgraded to 0.9.5-rc04",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "时间源顺序、隐藏状态与校准记录纳入备份导出和导入",
                "Source order, hidden state and calibration records are now included in backup export and import",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "分段控件、弹窗底部按钮、滚轮选择器等界面细节对齐 miuix 规范",
                "Segmented controls, dialog bottom buttons and wheel pickers are aligned to miuix conventions",
            ),
            ChangelogEntry(
                ChangelogCategory.Removed,
                "移除 IslandService 死字段、未使用的图标映射与无用资源",
                "Removed a dead field in IslandService, unused icon mappings and obsolete resources",
            ),
        )
    ),
    ChangelogVersion(
        "1.32", "2026-12-03", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "关于页新增「发送日志」入口：把版本、机型与崩溃记录汇总成一段，可自选文件夹保存为 .log 文件，或拉起系统分享面板发给他人，便于反馈问题",
                "New “Send log” entry on the About page: it gathers version, device model and crash records into one block, lets you save it as a .log file in a folder you choose, or hand it off through the system share sheet—so reporting a problem takes less work",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复关闭悬浮窗后，✕ 关闭按钮残留成屏幕上孤立图标的问题：用独立挂载标记替代不可靠的挂载标志判断；重复挂载按已挂载处理并对齐布局、不再清空引用；服务启动首帧去重避免重复初始化；关闭路径主动摘除视图，服务销毁时兜底清场",
                "Fixed the ✕ close button lingering as a stray icon on screen after closing the overlay: an explicit mounted flag replaces the unreliable attach flag, an already-added view is treated as mounted and only realigned, service startup no longer sets up twice on the first frame, and the close path removes views eagerly with a fallback cleanup on destroy",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复悬浮窗开关瞬间，✕ 先在左上角闪现再跳到胶囊右侧的问题：按钮先隐藏，等胶囊测量完、坐标对准后再显示",
                "Fixed the ✕ flashing in the top-left corner before jumping to the right edge of the capsule when toggling the overlay: the button stays hidden until the capsule has been measured and its position aligned",
            ),
        )
    ),
    ChangelogVersion(
        "1.31", "2026-12-03", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "事件倒计时：新建带目标时刻的事件，待开始 / 已结束分段切换，可设为当前倒计时；选中后首页大时钟、悬浮窗与超级岛切换为剩余时长（首页点按时钟区可切回当前时间）；事件随备份导出与导入",
                "Event countdown: create events with a target time, switch between pending and ended, and set one as the current countdown; once selected, the home clock, overlay and super island show the remaining time (tapping the clock area on the home page switches back to the current time); events travel with backup export and import",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "到点提醒：倒计时到期时发高重要性通知，播放系统默认提示音并震动；可在事件页开关，重复事件到点自动顺延到下一周期",
                "Due-time reminders: a high-importance notification with the system default sound and vibration when a countdown hits zero; toggled on the events page, and repeating events roll forward to the next cycle automatically",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "事件支持每天 / 每周重复；已结束事件可在「已结束」分段手动一键清空",
                "Events support daily and weekly repeats; ended events can be cleared in one tap from the ended tab",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "超级岛新增闹钟、秒表、沙漏、旗帜 4 个内置图标，全套岛图标改为与页面行标题一致的 miuix Symbol 线性单色风格，去掉彩色圆底；轮廓取自 Lucide Icons（ISC 协议），鸣谢页已列归属",
                "Added four built-in super island icons (alarm, stopwatch, hourglass, flag) and switched the whole island icon set to miuix Symbol line style matching page row titles, dropping the colored circular background; outlines come from Lucide Icons (ISC license) and are credited on the thanks page",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复自定义时间源新增 / 编辑弹窗关闭时跳过退场动画的问题：弹窗改为常驻组合树、由显示状态驱动进出场，打开时重置上次输入",
                "Fixed the add/edit custom time source dialog skipping its exit animation: the dialog now stays in the composition tree and is driven by a visibility state, resetting the previous input when reopened",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复倒计时秒数越界、出现 01:90 这类非法值的问题",
                "Fixed countdown seconds overflowing into illegal values such as 01:90",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复同时开启悬浮窗与超级岛时，关闭悬浮窗后超级岛仍在后台运行的问题：关闭悬浮窗（✕ / 通知栏关闭）现在整体退出，悬浮窗与岛一并收起；两个服务在开关关闭时也会自检自停",
                "Fixed the super island continuing to run in the background after closing the overlay while both were enabled: closing the overlay (✕ or from the notification) now exits both, and each service shuts itself down when its switch is turned off",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "输入、字体导入、自定义源弹窗的底部按钮固定在滚动区外，长文本或键盘弹起时不再随正文一起滚走",
                "Bottom buttons in the input, font import and custom source dialogs are pinned outside the scrolling area, so long text or a raised keyboard no longer scrolls them away",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "倒计时进行时悬浮窗与超级岛副行只显示事件名，收起时间源与 RTT；取消倒计时后恢复",
                "While a countdown is running, the overlay and super island subtitle show only the event name, hiding the time source and RTT; restored once the countdown is cleared",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "事件入口卡与事件列表行不再重复显示剩余时长，未结束项副行改显计时中状态",
                "The event entry card and event list rows no longer repeat the remaining time; unfinished items show a counting status in the subtitle instead",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "悬浮窗玻璃卡片精修为磨砂质感：20dp 大圆角、顶部轻微提亮做玻璃高光、细白描边收边",
                "Refined the overlay glass card into a frosted look: 20dp large corner radius, a slight highlight along the top for glass sheen, and a thin white stroke to close the edge",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "更新包安装前校验包名与签名和本机一致，不一致则取消安装，避免损坏包或被替换包装上",
                "The update APK is checked against the installed package name and signing certificate before installation and blocked on any mismatch, so corrupted or repackaged files cannot be installed",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "备份导入增加字段范围钳制与事件时间合法性校验，坏备份不再写坏当前配置",
                "Backup import now clamps field ranges and validates event target times, so a bad backup can no longer corrupt the current configuration",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "同步失败改为指数退避重试：连续失败时间隔逐步拉长并封顶，一次成功后恢复正常间隔",
                "Failed syncs now retry with exponential backoff: the interval grows on consecutive failures up to a cap and returns to normal after one success",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "事件页「待开始 / 已结束」分段切换时，高亮块平滑滑动、下方列表交叉淡入",
                "Switching the pending/ended tabs on the events page now slides the highlight smoothly while the list below cross-fades",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "事件新建 / 编辑的日期与时间改用 miuix 滚轮选择器，去掉系统原生日历 / 圆盘弹窗，风格与应用统一；修复滚轮拨动不生效的问题",
                "Event creation and editing use miuix wheel pickers for the date and time instead of the system calendar/clock dialogs, matching the app's style; also fixed wheels ignoring their input",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "「待开始 / 已结束」分段改为连体胶囊轨道，高度与间隔对齐 miuix 规范，选中 / 未选文字层级区分",
                "The pending/ended segmented control became a single connected capsule track with height and spacing aligned to miuix specs and a clearer hierarchy between selected and unselected text",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "事件目标时刻可选到秒：时间滚轮为时:分:秒，事件卡片目标时刻一并显示到秒",
                "Event target time can now be set down to the second: the time wheels are hour:minute:second and event cards show the target time with seconds as well",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "备份「导出为文件」改为系统保存选择器自选位置落盘 .json，不再拉起分享面板",
                "Backup “export to file” now opens the system save picker so you choose where the .json lands, instead of the share sheet",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "合并锁定位置与移动模式为单一锁定开关：开启锁定不可拖动，关闭即可自由拖动；旧备份的移动模式自动迁移为未锁定",
                "Lock position and move mode merged into a single lock switch: locked means not draggable, unlocked means freely draggable; the old move mode in backups migrates to unlocked",
            )
        )
    ),
    ChangelogVersion(
        "1.30", "2026-12-02", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "应用内下载并安装更新：检测到新版本后可直接在应用内下载 APK，独立进度弹窗展示下载百分比，支持取消与失败重试，完成后拉起系统安装；拿不到安装包直链时退回跳转发布页手动安装",
                "Downloading and installing updates in-app: once a new version is found you can download the APK inside the app with a dedicated progress dialog showing the percentage, cancel or retry on failure, then hand off to the system installer; when no direct APK link is available it falls back to the release page",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复导入字体、备份导入弹窗关闭时跳过退场动画的问题：弹窗改为常驻组合树、由显示状态驱动进出场，重新打开时重置上次输入与提示",
                "Fixed the font import and backup import dialogs skipping their exit animation: both now stay in the composition tree and are driven by a visibility state, resetting the previous input and message when reopened",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "关于页 Hero（图标、应用名、版本号）在顶栏与开发者分组之间垂直居中",
                "The About page hero (icon, app name, version) is vertically centered between the top bar and the developer group",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源显示名与同步失败原因接入多语言，按当前语言展示；更新检查的异常文案改为中性英文",
                "Time source display names and sync failure reasons are localized and shown in the current language; update check errors now use neutral English text",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "清理未引用的函数、字段、图标映射、字符串资源与导入，移除死代码",
                "Removed unreferenced functions, fields, icon mappings, string resources and imports as dead code",
            ),
            ChangelogEntry(
                ChangelogCategory.Removed,
                "移除一批未使用的 miuix Symbol 图标映射与旧版分组占位逻辑",
                "Removed a batch of unused miuix Symbol icon mappings and the old placeholder grouping logic",
            ),
        )
    ),
    ChangelogVersion(
        "1.29", "2026-12-02", listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复更新对话框关闭时没有退场动画的问题：弹窗改为常驻、由显示状态驱动进出场，退场期间继续渲染最近一次内容",
                "Fixed the update dialog closing without an exit animation: it now stays composed and is driven by a visibility state, still rendering the last content while leaving",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复捐赠弹窗入场动画卡顿、位置突兀的问题：收款码编码移到后台线程并加缓存，入场不再被主线程阻塞",
                "Fixed the donate dialog stuttering on entry and jumping into place: the payment QR encoding moved to a background thread with caching, so entry no longer blocks the main thread",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "「已是最新版本」提示只保留版本号，不再附带更新来源后缀",
                "The “already up to date” message now shows only the version number, without the update source suffix",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "捐赠弹窗正文区加上高度上限并可滚动，关闭按钮固定在底部，与更新对话框保持一致",
                "The donate dialog body is capped in height and scrollable, with its close button pinned at the bottom to match the update dialog",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "底栏「显示」图标改为 ScreenMirroring，关于页「更新日志」图标改为 Merge",
                "Changed the bottom bar Display icon to ScreenMirroring and the About page changelog icon to Merge",
            ),
        )
    ),
    ChangelogVersion(
        "1.28", "2026-12-02", listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复检测到新版本后更新对话框不弹出的问题：对话框状态未被弹窗宿主收集，已在根层级补宿主",
                "Fixed the update dialog not appearing after a new version was detected: its state was not collected by the popup host, which has now been added at the root level",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "检查更新新增 jsDelivr 镜像兜底：API 限流或网页不可达时，从镜像读取 version.json 获取最新版本号",
                "Update checks gained a jsDelivr mirror fallback: when the API is rate limited or the web page is unreachable, the latest version is read from version.json on the mirror",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "更新对话框改为规范样式：标题「更新日志」，底部「取消 / 更新」按钮固定常驻，日志区独立滚动",
                "The update dialog was restyled: titled “Release notes”, with pinned Cancel/Update buttons at the bottom and a separately scrolling notes area",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "有新版本时检查更新行显示「有新版本」摘要与红点，关闭对话框后提示保留，再点可重新打开",
                "When a new version exists, the check row shows a “new version” summary with a red dot; the hint stays after closing the dialog and tapping it reopens the dialog",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "精简更新提示，移除与弹窗重复的成功 / 等待 Toast，失败与已是最新仍保留提示",
                "Streamlined update prompts by dropping toasts that duplicated the dialog; failures and the up-to-date message still show",
            ),
        )
    ),
    ChangelogVersion(
        "1.27", "2026-12-02", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "捐赠弹窗微信 / 支付宝改为展示收款二维码，下方保留可直接打开或复制的链接",
                "The donate dialog now shows WeChat/Alipay payment QR codes, keeping the links below for direct opening or copying",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "新版本提示由内联 Snackbar 改为规范模态更新对话框，弹窗内只展示最新版本小节与版本号",
                "The new version hint became a proper modal update dialog instead of an inline snackbar, showing only the latest version section and its version number",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "各设置行补齐 miuix Symbol 行首图标，行首图标尺寸调整为 26dp",
                "Added miuix Symbol leading icons to the remaining settings rows and sized them at 26dp",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "液态玻璃底栏图标放大到 24dp、标签加粗到 12sp",
                "Enlarged the liquid glass bottom bar icons to 24dp and thickened the labels to 12sp",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "一批页面与底栏图标按 Symbol 语义重新归位",
                "Repositioned a batch of page and bottom bar icons according to their Symbol semantics",
            ),
            ChangelogEntry(
                ChangelogCategory.Removed,
                "移除图标风格选择器与 Lucide / Tabler / Heroicons 三套第三方图标集，只保留默认 miuix Symbol；同步清理持久化项、备份字段与对应依赖",
                "Removed the icon style picker and the Lucide/Tabler/Heroicons third-party icon sets, keeping only the default miuix Symbol set; the persisted option, backup field and related dependencies were cleaned up as well",
            ),
        )
    ),
    ChangelogVersion(
        "1.26", "2026-12-02", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "应用内语言切换：跟随系统 / 中文 / English",
                "In-app language switching: follow system, Chinese or English",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "图标风格可切换：内置 Symbol 之外，新增 Lucide、Tabler、Heroicons 三套线性图标集",
                "Switchable icon styles: in addition to the built-in Symbol set, added Lucide, Tabler and Heroicons line icon sets",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "关于页 GitHub、捐赠弹窗微信 / 支付宝改用 simple-icons 官方品牌标",
                "The About page GitHub icon and the donate dialog WeChat/Alipay icons now use the official simple-icons brand marks",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复关于页 Hero 图标偶发上移压住大标题的问题",
                "Fixed the About page hero icon occasionally drifting up and covering the large title",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "更新日志按「新增 / 修复 / 优化 / 变更 / 移除」分类展示，并标注发布日期",
                "The changelog is grouped into Added/Fixed/Improved/Changed/Removed and shows release dates",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "捐赠入口支持直接跳转微信 / 支付宝链接，无法唤起时复制到剪贴板",
                "Donation links open WeChat/Alipay directly and are copied to the clipboard when the app cannot be launched",
            ),
        )
    ),
    ChangelogVersion(
        "1.25", "2026-12-01", listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "检查更新在 GitHub 接口被限流（HTTP 403/429）时自动回退到网页查询，不再直接报错",
                "Update checks automatically fall back to the web page when the GitHub API is rate limited (HTTP 403/429) instead of failing outright",
            ),
        )
    ),
    ChangelogVersion(
        "1.24", "2026-12-01", listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "超级岛的图标与自定义内容样式并回「超级岛」二级页，不再单独进入三级页面",
                "The super island icon and custom content settings moved back into the super island page instead of a separate third-level page",
            ),
        )
    ),
    ChangelogVersion(
        "1.23", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "悬浮窗、超级岛开关不再被首页总开关置灰，随时可改；它们决定总开关打开后往哪显示",
                "The overlay and super island switches are no longer greyed out by the home master switch and can be changed at any time; they decide where content shows once the master switch is on",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "关于页「项目」顺序调整为：检查更新、GitHub、更新日志、引用项目、隐私协议、问题反馈",
                "Reordered the About page project section to: check for updates, GitHub, changelog, referenced projects, privacy policy, feedback",
            ),
        )
    ),
    ChangelogVersion(
        "1.22", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "显示页拆为两条纯箭头入口，「悬浮窗」「超级岛」各自进入二级页管理自己的设置",
                "The display page split into two arrow-only entries, each opening its own page for overlay or super island settings",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "悬浮窗与超级岛完全独立，不开悬浮窗也能单独开启超级岛，两者互不联动",
                "The overlay and super island are fully independent—the island can be enabled without the overlay, with nothing linked between them",
            ),
        )
    ),
    ChangelogVersion(
        "1.21", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "显示页移除重复的总开关（总开关保留在首页），页面只分「悬浮窗」「超级岛」两块",
                "Removed the duplicated master switch from the display page (it stays on the home page); the page now only has overlay and island sections",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "超级岛依附悬浮窗，关闭悬浮窗时岛一并关闭；悬浮窗未开启时岛开关置灰不可点",
                "The super island depended on the overlay and closed together with it; the island switch was greyed out while the overlay was off",
            ),
        )
    ),
    ChangelogVersion(
        "1.20", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "加入崩溃记录，下次启动会弹出上次的崩溃栈，便于定位闪退",
                "Added crash logging: the previous crash stack is shown on the next launch to help pin down force closes",
            ),
        )
    ),
    ChangelogVersion(
        "1.19", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "「展示目标」拆成「悬浮窗」「超级岛」两个独立开关，可单选也可同时开",
                "“Display target” split into two independent switches, overlay and super island, usable alone or together",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "超级岛改为离开应用后才出现，回到应用里自动收起",
                "The super island only appears after you leave the app and collapses automatically when you return",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "透明穿透样式的 ✕ 移入胶囊内部右侧，不再浮在胶囊外",
                "In the transparent style the ✕ moved inside the capsule's right edge instead of floating outside it",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "悬浮窗页重排为「总开关 → 两个去向」，文案整体精简",
                "Reorganized the overlay page into the master switch followed by the two destinations, with tighter copy throughout",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "设置页移除多余提示文案",
                "Removed redundant hint text from the settings page",
            ),
        )
    ),
    ChangelogVersion(
        "1.18", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "透明穿透样式新增独立的 ✕ 小圆点；该样式下胶囊窗口整体不可触摸，之前完全没有关闭入口",
                "Added a separate ✕ dot for the transparent style: the capsule window is fully non-touchable there, so there had been no way to close it at all",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "前台服务通知增加「关闭悬浮窗」动作，通知栏下拉即可关",
                "Added a “close overlay” action to the foreground service notification, so the overlay can be closed straight from the notification shade",
            ),
        )
    ),
    ChangelogVersion(
        "1.17", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "「时间格式」对超级岛也生效，岛上自动省略毫秒，只显示到秒",
                "The time format now applies to the super island too; milliseconds are omitted there and only seconds are shown",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "「网络延迟补偿」只对 HTTP 源生效，NTP 源不再被重复补偿",
                "“Network delay compensation” now applies to HTTP sources only, so NTP sources are no longer compensated twice",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "「系统」时间源固定在第一位，不可拖动、不可移除",
                "The System time source is pinned first and cannot be dragged or removed",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "「检查更新」移到关于页；版本号改为只从构建配置读取一处",
                "“Check for updates” moved to the About page; the version number is now read from a single build configuration value",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源列表改为整页可拖拽，拖到屏幕边缘会自动滚动",
                "The time source list can be dragged across the whole page and auto-scrolls when dragged to the screen edge",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "删除自定义源时一并清理它的校准记录；备份 JSON 增加 schema 字段",
                "Deleting a custom source now also clears its calibration record; the backup JSON gained a schema field",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "清理死代码与废弃配置项；「顶栏模糊」改名「模糊效果」",
                "Cleaned up dead code and obsolete settings; “top bar blur” was renamed to “blur effect”",
            ),
        )
    ),
    ChangelogVersion(
        "1.16", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "自定义岛内容拆为左侧文字与右侧时间格式两个输入框",
                "Custom island content split into two fields: left text and right time format",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "岛上图标缩小并加内边距",
                "Shrank the island icon and added padding around it",
            ),
        )
    ),
    ChangelogVersion(
        "1.15", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "「锁定位置」与「移动模式」互斥，开启一个自动关闭另一个",
                "“Lock position” and “move mode” became mutually exclusive: enabling one disables the other",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "悬浮窗页按展示目标只显示相关设置（超级岛 / 悬浮窗 / 两者）",
                "The overlay page now only shows settings relevant to the chosen display target (island, overlay or both)",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "超级岛图标换为 Material Symbols 圆底图标",
                "The super island icon switched to Material Symbols with a circular background",
            ),
        )
    ),
    ChangelogVersion(
        "1.14", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "新增「通知样式」页，超级岛图标可在时钟 / 日历 / 地球 / 自定义图片间切换",
                "Added a notification style page where the super island icon can be switched among clock, calendar, globe and a custom image",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "支持自定义岛内容，按日期格式符输出（留空显示 Live Clock）",
                "Custom island content is supported, formatted with date pattern symbols (leave it empty to show Live Clock)",
            ),
        )
    ),
    ChangelogVersion(
        "1.13", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "「液态玻璃」收起/展开加入过渡动画（高度伸缩 + 淡入淡出）",
                "Added a transition animation (height expansion plus fade) when collapsing and expanding the liquid glass bar",
            ),
        )
    ),
    ChangelogVersion(
        "1.12", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源管理支持长按整行拖拽排序，去掉上下移动箭头",
                "Time source management supports long-press drag reordering of whole rows, replacing the up/down arrows",
            ),
        )
    ),
    ChangelogVersion(
        "1.11", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "关掉「悬浮底栏」后，「液态玻璃」整行自动收起，与系统设置一致",
                "Turning off the floating bottom bar now collapses the liquid glass row automatically, consistent with system settings",
            ),
        )
    ),
    ChangelogVersion(
        "1.10", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "新增 NTP 时间源（阿里云 / 腾讯 / 国家授时中心），UDP 直连，采样三次取最优",
                "Added NTP time sources (Alibaba Cloud, Tencent, National Time Service Center) over UDP, sampling three times and keeping the best",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "设置新增「检查更新」，读取 GitHub Releases 最新版本并跳转发布页",
                "Added “check for updates” to settings, reading the latest version from GitHub Releases and opening the release page",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "冷启动接入系统 SplashScreen，消除首帧白屏",
                "Cold start now uses the system SplashScreen, removing the white first frame",
            ),
        )
    ),
    ChangelogVersion(
        "1.09", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "底栏默认态改为浅灰胶囊，静止无折射，按压时才出现折射气泡",
                "The bottom bar default became a light gray capsule with no refraction at rest; the refraction bubble only appears while pressing",
            ),
        )
    ),
    ChangelogVersion(
        "1.08", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "液态玻璃恢复上游绘制层级，选中胶囊覆盖内容并对页面/页签内容做折射，与 KernelSU 的放大气泡一致",
                "Restored the upstream liquid glass drawing order so the selected capsule covers and refracts the content, matching the magnified bubble in KernelSU",
            ),
        )
    ),
    ChangelogVersion(
        "1.07", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "液态玻璃恢复完整折射，选中胶囊移到内容层下方绘制，玻璃底色改回亮色，边缘高光常驻",
                "Restored full refraction in the liquid glass bar: the selected capsule is drawn beneath the content layer, the glass tint is bright again, and the edge highlight stays visible",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源管理的编辑按钮改用与返回箭头同款的 GlassIconButton",
                "The edit button in time source management now uses the same GlassIconButton as the back arrow",
            ),
        )
    ),
    ChangelogVersion(
        "1.06", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "设置里的「玻璃强度」四档改为「液态玻璃」开关，开 = 完整液态玻璃，关 = 实色底栏，不再有中间档",
                "The four-step “glass intensity” became a single “liquid glass” switch: on means full liquid glass, off means a solid bar, with no intermediate steps",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复底栏选中态，胶囊不再遮挡选中项图标，选中项主题色高亮，胶囊常驻一道细高光边",
                "Fixed the bottom bar selection state: the capsule no longer covers the selected icon, the selection is highlighted in the theme color, and the capsule keeps a thin highlight edge",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源管理的「编辑 / 完成」改为与返回箭头同款的圆形图标按钮",
                "The edit/done action in time source management became a circular icon button matching the back arrow",
            ),
        )
    ),
    ChangelogVersion(
        "1.05", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "底栏选中态图标的层级修正",
                "Fixed the layering of the selected bottom bar icon",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "省电档保留背景模糊、不做折射，不再退化成灰色实心底",
                "The power saver tier keeps background blur without refraction and no longer degrades into a solid gray background",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源管理的「编辑 / 完成」改为纯图标按钮，与返回箭头风格一致",
                "The edit/done action in time source management became an icon-only button matching the back arrow",
            ),
        )
    ),
    ChangelogVersion(
        "1.04", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "关于页 Hero 改回完全静态，不淡出、不缩放、不改高度，跟着列表自然滚出，修掉上滑被往下推的抽搐",
                "The About page hero is fully static again—no fade, scale or height change—and scrolls out naturally with the list, fixing the jitter that pushed it down when scrolling up",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "去掉滚动时为 Hero 做的高度动画，避免列表每帧重新测量造成掉帧",
                "Removed the height animation applied to the hero while scrolling, avoiding per-frame list remeasurement and dropped frames",
            ),
        )
    ),
    ChangelogVersion(
        "1.03", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "关于页 Hero 改为「高度一起收」，滚动后图标区随渐隐同步塌缩，不再留下空白",
                "The About page hero now collapses its height together with the fade, so no blank space is left behind",
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "Hero 折叠由离散滚动阈值 + 320ms 缓动驱动，避免高度变化反向影响滚动偏移造成抖动",
                "Hero collapse is driven by a discrete scroll threshold plus a 320ms ease, stopping height changes from feeding back into the scroll offset and causing jitter",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "仓库补齐发布工程化（LICENSE / README / CHANGELOG / Issue 模板 / Release workflow / 签名配置 / 截图）",
                "Completed release engineering in the repository (LICENSE, README, CHANGELOG, issue templates, release workflow, signing configuration, screenshots)",
            ),
        )
    ),
    ChangelogVersion(
        "1.02", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "「编辑 / 完成」改用 Miuix 自带文字按钮，顶栏右侧不再自绘可点文本",
                "The edit/done action now uses Miuix's built-in text button instead of custom clickable text in the top bar",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源页去掉「可排序」「删除模式」等提示文案",
                "Removed hint copy such as “sortable” and “delete mode” from the time source page",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "重写完整隐私协议，涵盖收集范围、校时请求、本地存储、六项权限、超级岛、第三方组件、权利与免责",
                "Rewrote the full privacy policy covering what is collected, time sync requests, local storage, the six permissions, the super island, third-party components, rights and disclaimers",
            ),
            ChangelogEntry(
                ChangelogCategory.Removed,
                "清理测试性内容，自定义时间源页移除「测试第一个」按钮与结果区",
                "Removed test-only content, including the “test the first one” button and its result area on the custom time source page",
            ),
        )
    ),
    ChangelogVersion(
        "1.01", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "图标统一为 Material Symbols Rounded，不再混用线性与字体类图标",
                "Unified icons to Material Symbols Rounded instead of mixing line and font-style icons",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "设置页填充主题、Monet、页面背景、界面缩放、悬浮底栏、玻璃强度、顶栏模糊等可调项",
                "The settings page gained adjustable items: theme, Monet, page background, interface scale, floating bottom bar, glass intensity and top bar blur",
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "取消「主题」二级页，减少一层跳转",
                "Removed the separate theme page to save one navigation step",
            ),
        )
    ),
    ChangelogVersion(
        "1.00", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "超级岛改为原生接入，直接写 focus 参数，跳过模块代理，刷新更快（岛上只显示到秒）",
                "The super island moved to native integration by writing the focus parameters directly, skipping the module proxy for faster refreshes (the island only shows to the second)",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "悬浮窗三种样式：透明穿透胶囊 / 深色玻璃胶囊 / 5×7 点阵数字",
                "Three overlay styles: transparent pass-through capsule, dark glass capsule and 5×7 dot-matrix digits",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "新增「外观与样式」二级页，样式、字号、字体、背景色、文字色集中管理",
                "Added an appearance and style page that centralizes style, font size, font, background color and text color",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "新增「时间源管理」二级页，全部时间源可排序，右上角「编辑」进入删除模式",
                "Added a time source management page where all sources can be reordered, with an edit action in the top-right corner to enter delete mode",
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "时间源顺序与隐藏状态持久化",
                "Time source order and hidden state are persisted",
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "去掉设置页与时间页重复的时间源入口",
                "Removed the duplicated time source entry from the settings and time pages",
            ),
        )
    ),
)
