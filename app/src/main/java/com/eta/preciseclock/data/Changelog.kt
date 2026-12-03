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
data class ChangelogEntry(val category: ChangelogCategory, val text: String)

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
        "1.32", "2026-12-03", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "关于页新增「发送日志」入口：把版本、机型与崩溃记录汇总成一段，可自选文件夹保存为 .log 文件，或拉起系统分享面板发给他人，便于反馈问题"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复关闭悬浮窗后，✕ 关闭按钮残留成屏幕上孤立图标的问题：用独立挂载标记替代不可靠的挂载标志判断；重复挂载按已挂载处理并对齐布局、不再清空引用；服务启动首帧去重避免重复初始化；关闭路径主动摘除视图，服务销毁时兜底清场"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复悬浮窗开关瞬间，✕ 先在左上角闪现再跳到胶囊右侧的问题：按钮先隐藏，等胶囊测量完、坐标对准后再显示"
            ),
        )
    ),
    ChangelogVersion(
        "1.31", "2026-12-03", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "事件倒计时：新建带目标时刻的事件，待开始 / 已结束分段切换，可设为当前倒计时；选中后首页大时钟、悬浮窗与超级岛切换为剩余时长（首页点按时钟区可切回当前时间）；事件随备份导出与导入"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "到点提醒：倒计时到期时发高重要性通知，播放系统默认提示音并震动；可在事件页开关，重复事件到点自动顺延到下一周期"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "事件支持每天 / 每周重复；已结束事件可在「已结束」分段手动一键清空"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "超级岛新增闹钟、秒表、沙漏、旗帜 4 个内置图标，全套岛图标改为与页面行标题一致的 miuix Symbol 线性单色风格，去掉彩色圆底；轮廓取自 Lucide Icons（ISC 协议），鸣谢页已列归属"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复自定义时间源新增 / 编辑弹窗关闭时跳过退场动画的问题：弹窗改为常驻组合树、由显示状态驱动进出场，打开时重置上次输入"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复倒计时秒数越界、出现 01:90 这类非法值的问题"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复同时开启悬浮窗与超级岛时，关闭悬浮窗后超级岛仍在后台运行的问题：关闭悬浮窗（✕ / 通知栏关闭）现在整体退出，悬浮窗与岛一并收起；两个服务在开关关闭时也会自检自停"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "输入、字体导入、自定义源弹窗的底部按钮固定在滚动区外，长文本或键盘弹起时不再随正文一起滚走"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "倒计时进行时悬浮窗与超级岛副行只显示事件名，收起时间源与 RTT；取消倒计时后恢复"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "事件入口卡与事件列表行不再重复显示剩余时长，未结束项副行改显计时中状态"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "悬浮窗玻璃卡片精修为磨砂质感：20dp 大圆角、顶部轻微提亮做玻璃高光、细白描边收边"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "更新包安装前校验包名与签名和本机一致，不一致则取消安装，避免损坏包或被替换包装上"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "备份导入增加字段范围钳制与事件时间合法性校验，坏备份不再写坏当前配置"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "同步失败改为指数退避重试：连续失败时间隔逐步拉长并封顶，一次成功后恢复正常间隔"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "事件页「待开始 / 已结束」分段切换时，高亮块平滑滑动、下方列表交叉淡入"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "事件新建 / 编辑的日期与时间改用 miuix 滚轮选择器，去掉系统原生日历 / 圆盘弹窗，风格与应用统一；修复滚轮拨动不生效的问题"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "「待开始 / 已结束」分段改为连体胶囊轨道，高度与间隔对齐 miuix 规范，选中 / 未选文字层级区分"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "事件目标时刻可选到秒：时间滚轮为时:分:秒，事件卡片目标时刻一并显示到秒"
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "备份「导出为文件」改为系统保存选择器自选位置落盘 .json，不再拉起分享面板"
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "合并锁定位置与移动模式为单一锁定开关：开启锁定不可拖动，关闭即可自由拖动；旧备份的移动模式自动迁移为未锁定"
            )
        )
    ),
    ChangelogVersion(
        "1.30", "2026-12-02", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "应用内下载并安装更新：检测到新版本后可直接在应用内下载 APK，独立进度弹窗展示下载百分比，支持取消与失败重试，完成后拉起系统安装；拿不到安装包直链时退回跳转发布页手动安装"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复导入字体、备份导入弹窗关闭时跳过退场动画的问题：弹窗改为常驻组合树、由显示状态驱动进出场，重新打开时重置上次输入与提示"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "关于页 Hero（图标、应用名、版本号）在顶栏与开发者分组之间垂直居中"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源显示名与同步失败原因接入多语言，按当前语言展示；更新检查的异常文案改为中性英文"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "清理未引用的函数、字段、图标映射、字符串资源与导入，移除死代码"
            ),
            ChangelogEntry(
                ChangelogCategory.Removed,
                "移除一批未使用的 miuix Symbol 图标映射与旧版分组占位逻辑"
            ),
        )
    ),
    ChangelogVersion(
        "1.29", "2026-12-02", listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复更新对话框关闭时没有退场动画的问题：弹窗改为常驻、由显示状态驱动进出场，退场期间继续渲染最近一次内容"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复捐赠弹窗入场动画卡顿、位置突兀的问题：收款码编码移到后台线程并加缓存，入场不再被主线程阻塞"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "「已是最新版本」提示只保留版本号，不再附带更新来源后缀"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "捐赠弹窗正文区加上高度上限并可滚动，关闭按钮固定在底部，与更新对话框保持一致"
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "底栏「显示」图标改为 ScreenMirroring，关于页「更新日志」图标改为 Merge"
            ),
        )
    ),
    ChangelogVersion(
        "1.28", "2026-12-02", listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复检测到新版本后更新对话框不弹出的问题：对话框状态未被弹窗宿主收集，已在根层级补宿主"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "检查更新新增 jsDelivr 镜像兜底：API 限流或网页不可达时，从镜像读取 version.json 获取最新版本号"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "更新对话框改为规范样式：标题「更新日志」，底部「取消 / 更新」按钮固定常驻，日志区独立滚动"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "有新版本时检查更新行显示「有新版本」摘要与红点，关闭对话框后提示保留，再点可重新打开"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "精简更新提示，移除与弹窗重复的成功 / 等待 Toast，失败与已是最新仍保留提示"
            ),
        )
    ),
    ChangelogVersion(
        "1.27", "2026-12-02", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "捐赠弹窗微信 / 支付宝改为展示收款二维码，下方保留可直接打开或复制的链接"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "新版本提示由内联 Snackbar 改为规范模态更新对话框，弹窗内只展示最新版本小节与版本号"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "各设置行补齐 miuix Symbol 行首图标，行首图标尺寸调整为 26dp"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "液态玻璃底栏图标放大到 24dp、标签加粗到 12sp"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "一批页面与底栏图标按 Symbol 语义重新归位"
            ),
            ChangelogEntry(
                ChangelogCategory.Removed,
                "移除图标风格选择器与 Lucide / Tabler / Heroicons 三套第三方图标集，只保留默认 miuix Symbol；同步清理持久化项、备份字段与对应依赖"
            ),
        )
    ),
    ChangelogVersion(
        "1.26", "2026-12-02", listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "应用内语言切换：跟随系统 / 中文 / English"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "图标风格可切换：内置 Symbol 之外，新增 Lucide、Tabler、Heroicons 三套线性图标集"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "关于页 GitHub、捐赠弹窗微信 / 支付宝改用 simple-icons 官方品牌标"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复关于页 Hero 图标偶发上移压住大标题的问题"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "更新日志按「新增 / 修复 / 优化 / 变更 / 移除」分类展示，并标注发布日期"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "捐赠入口支持直接跳转微信 / 支付宝链接，无法唤起时复制到剪贴板"
            ),
        )
    ),
    ChangelogVersion(
        "1.25", "2026-12-01", listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "检查更新在 GitHub 接口被限流（HTTP 403/429）时自动回退到网页查询，不再直接报错"
            ),
        )
    ),
    ChangelogVersion(
        "1.24", "2026-12-01", listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "超级岛的图标与自定义内容样式并回「超级岛」二级页，不再单独进入三级页面"
            ),
        )
    ),
    ChangelogVersion(
        "1.23", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "悬浮窗、超级岛开关不再被首页总开关置灰，随时可改；它们决定总开关打开后往哪显示"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "关于页「项目」顺序调整为：检查更新、GitHub、更新日志、引用项目、隐私协议、问题反馈"
            ),
        )
    ),
    ChangelogVersion(
        "1.22", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "显示页拆为两条纯箭头入口，「悬浮窗」「超级岛」各自进入二级页管理自己的设置"
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "悬浮窗与超级岛完全独立，不开悬浮窗也能单独开启超级岛，两者互不联动"
            ),
        )
    ),
    ChangelogVersion(
        "1.21", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "显示页移除重复的总开关（总开关保留在首页），页面只分「悬浮窗」「超级岛」两块"
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "超级岛依附悬浮窗，关闭悬浮窗时岛一并关闭；悬浮窗未开启时岛开关置灰不可点"
            ),
        )
    ),
    ChangelogVersion(
        "1.20", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "加入崩溃记录，下次启动会弹出上次的崩溃栈，便于定位闪退"
            ),
        )
    ),
    ChangelogVersion(
        "1.19", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "「展示目标」拆成「悬浮窗」「超级岛」两个独立开关，可单选也可同时开"
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "超级岛改为离开应用后才出现，回到应用里自动收起"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "透明穿透样式的 ✕ 移入胶囊内部右侧，不再浮在胶囊外"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "悬浮窗页重排为「总开关 → 两个去向」，文案整体精简"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "设置页移除多余提示文案"
            ),
        )
    ),
    ChangelogVersion(
        "1.18", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "透明穿透样式新增独立的 ✕ 小圆点；该样式下胶囊窗口整体不可触摸，之前完全没有关闭入口"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "前台服务通知增加「关闭悬浮窗」动作，通知栏下拉即可关"
            ),
        )
    ),
    ChangelogVersion(
        "1.17", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "「时间格式」对超级岛也生效，岛上自动省略毫秒，只显示到秒"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "「网络延迟补偿」只对 HTTP 源生效，NTP 源不再被重复补偿"
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "「系统」时间源固定在第一位，不可拖动、不可移除"
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "「检查更新」移到关于页；版本号改为只从构建配置读取一处"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源列表改为整页可拖拽，拖到屏幕边缘会自动滚动"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "删除自定义源时一并清理它的校准记录；备份 JSON 增加 schema 字段"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "清理死代码与废弃配置项；「顶栏模糊」改名「模糊效果」"
            ),
        )
    ),
    ChangelogVersion(
        "1.16", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "自定义岛内容拆为左侧文字与右侧时间格式两个输入框"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "岛上图标缩小并加内边距"
            ),
        )
    ),
    ChangelogVersion(
        "1.15", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "「锁定位置」与「移动模式」互斥，开启一个自动关闭另一个"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "悬浮窗页按展示目标只显示相关设置（超级岛 / 悬浮窗 / 两者）"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "超级岛图标换为 Material Symbols 圆底图标"
            ),
        )
    ),
    ChangelogVersion(
        "1.14", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "新增「通知样式」页，超级岛图标可在时钟 / 日历 / 地球 / 自定义图片间切换"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "支持自定义岛内容，按日期格式符输出（留空显示 Live Clock）"
            ),
        )
    ),
    ChangelogVersion(
        "1.13", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "「液态玻璃」收起/展开加入过渡动画（高度伸缩 + 淡入淡出）"
            ),
        )
    ),
    ChangelogVersion(
        "1.12", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源管理支持长按整行拖拽排序，去掉上下移动箭头"
            ),
        )
    ),
    ChangelogVersion(
        "1.11", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "关掉「悬浮底栏」后，「液态玻璃」整行自动收起，与系统设置一致"
            ),
        )
    ),
    ChangelogVersion(
        "1.10", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Added,
                "新增 NTP 时间源（阿里云 / 腾讯 / 国家授时中心），UDP 直连，采样三次取最优"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "设置新增「检查更新」，读取 GitHub Releases 最新版本并跳转发布页"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "冷启动接入系统 SplashScreen，消除首帧白屏"
            ),
        )
    ),
    ChangelogVersion(
        "1.09", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "底栏默认态改为浅灰胶囊，静止无折射，按压时才出现折射气泡"
            ),
        )
    ),
    ChangelogVersion(
        "1.08", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "液态玻璃恢复上游绘制层级，选中胶囊覆盖内容并对页面/页签内容做折射，与 KernelSU 的放大气泡一致"
            ),
        )
    ),
    ChangelogVersion(
        "1.07", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "液态玻璃恢复完整折射，选中胶囊移到内容层下方绘制，玻璃底色改回亮色，边缘高光常驻"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源管理的编辑按钮改用与返回箭头同款的 GlassIconButton"
            ),
        )
    ),
    ChangelogVersion(
        "1.06", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "设置里的「玻璃强度」四档改为「液态玻璃」开关，开 = 完整液态玻璃，关 = 实色底栏，不再有中间档"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "修复底栏选中态，胶囊不再遮挡选中项图标，选中项主题色高亮，胶囊常驻一道细高光边"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源管理的「编辑 / 完成」改为与返回箭头同款的圆形图标按钮"
            ),
        )
    ),
    ChangelogVersion(
        "1.05", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "底栏选中态图标的层级修正"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "省电档保留背景模糊、不做折射，不再退化成灰色实心底"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源管理的「编辑 / 完成」改为纯图标按钮，与返回箭头风格一致"
            ),
        )
    ),
    ChangelogVersion(
        "1.04", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "关于页 Hero 改回完全静态，不淡出、不缩放、不改高度，跟着列表自然滚出，修掉上滑被往下推的抽搐"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "去掉滚动时为 Hero 做的高度动画，避免列表每帧重新测量造成掉帧"
            ),
        )
    ),
    ChangelogVersion(
        "1.03", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "关于页 Hero 改为「高度一起收」，滚动后图标区随渐隐同步塌缩，不再留下空白"
            ),
            ChangelogEntry(
                ChangelogCategory.Fixed,
                "Hero 折叠由离散滚动阈值 + 320ms 缓动驱动，避免高度变化反向影响滚动偏移造成抖动"
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "仓库补齐发布工程化（LICENSE / README / CHANGELOG / Issue 模板 / Release workflow / 签名配置 / 截图）"
            ),
        )
    ),
    ChangelogVersion(
        "1.02", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "「编辑 / 完成」改用 Miuix 自带文字按钮，顶栏右侧不再自绘可点文本"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "时间源页去掉「可排序」「删除模式」等提示文案"
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "重写完整隐私协议，涵盖收集范围、校时请求、本地存储、六项权限、超级岛、第三方组件、权利与免责"
            ),
            ChangelogEntry(
                ChangelogCategory.Removed,
                "清理测试性内容，自定义时间源页移除「测试第一个」按钮与结果区"
            ),
        )
    ),
    ChangelogVersion(
        "1.01", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Changed,
                "图标统一为 Material Symbols Rounded，不再混用线性与字体类图标"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "设置页填充主题、Monet、页面背景、界面缩放、悬浮底栏、玻璃强度、顶栏模糊等可调项"
            ),
            ChangelogEntry(
                ChangelogCategory.Changed,
                "取消「主题」二级页，减少一层跳转"
            ),
        )
    ),
    ChangelogVersion(
        "1.00", null, listOf(
            ChangelogEntry(
                ChangelogCategory.Improved,
                "超级岛改为原生接入，直接写 focus 参数，跳过模块代理，刷新更快（岛上只显示到秒）"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "悬浮窗三种样式：透明穿透胶囊 / 深色玻璃胶囊 / 5×7 点阵数字"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "新增「外观与样式」二级页，样式、字号、字体、背景色、文字色集中管理"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "新增「时间源管理」二级页，全部时间源可排序，右上角「编辑」进入删除模式"
            ),
            ChangelogEntry(
                ChangelogCategory.Added,
                "时间源顺序与隐藏状态持久化"
            ),
            ChangelogEntry(
                ChangelogCategory.Improved,
                "去掉设置页与时间页重复的时间源入口"
            ),
        )
    ),
)
