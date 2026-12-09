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
    ),    ChangelogVersion(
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
    ),    ChangelogVersion(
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
    ),    ChangelogVersion(
        "1.54", "2026-12-06", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "悬浮窗外观新增「毫秒颜色」与「副行颜色」两项独立配色：小数点后的毫秒段可单独着色，默认蓝色高亮；时间源与延迟小字可单独设色，默认跟随文字颜色并降透明度",
                "The overlay appearance adds separate Millis Color and Sub-line Color options: the millisecond part after the dot can be tinted on its own, blue by default; the source and delay text can be colored independently, following the text color with reduced opacity by default",
            ),
        )
    ),    ChangelogVersion(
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
    ),    ChangelogVersion(
        "1.52", "2026-12-06", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "首次启动引导的「选择展示方式」页新增「首页启动浮钮」开关：引导里即可决定是否保留首页右下角的玻璃启动钮，默认开启；该开关与悬浮窗 / 超级岛 / 两者都要三个互斥选项互不干扰",
                "The display-mode step of the first-launch tour adds a Home-page launch button switch: decide right in the tour whether to keep the glass button at the bottom right, on by default; it works independently of the floating window / super island / both choices",
            ),
        )
    ),    ChangelogVersion(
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
    ),    ChangelogVersion(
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
    ),    ChangelogVersion(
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
    ),    ChangelogVersion(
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
    ),    ChangelogVersion(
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
    ),    ChangelogVersion(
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
    ),    ChangelogVersion(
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
    ),    ChangelogVersion(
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
