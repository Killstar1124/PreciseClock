<div align="center">

<img src="app/src/main/res/drawable-nodpi/app_icon.png" width="120" alt="PreciseClock" />

# 精准时间 PreciseClock

**毫秒级网络校时 · 悬浮时钟 · 超级岛**

[![下载最新版](https://img.shields.io/badge/下载最新版-APK-3DDC84.svg)](https://github.com/Killstar1124/PreciseClock/releases/latest)
[![Build](https://github.com/Killstar1124/PreciseClock/actions/workflows/build.yml/badge.svg)](https://github.com/Killstar1124/PreciseClock/actions/workflows/build.yml)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)
[![minSdk](https://img.shields.io/badge/minSdk-26-3DDC84.svg)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.x-7F52FF.svg)](https://kotlinlang.org)

</div>

---

## 这是什么

一个给「抢购」「秒杀」「准点开抢」用的小工具：把服务器时间拉到本机，然后用一个能浮在任意应用上层的
毫秒时钟盯着倒计时，到点就点。

整个界面基于 [Miuix](https://github.com/compose-miuix-ui/miuix)（HyperOS 风格 Compose 组件库），
底栏是移植自 Miuix 官方示例的 iOS 26 液态玻璃实现，超级岛走系统原生 focus 参数直连。

## 功能

| 模块 | 能力 |
| --- | --- |
| **校时** | 系统时间 / 电商 / 银行 / NTP / 自定义接口，HTTP 抓时间戳或 NTP 报文，按往返延迟补偿，支持固定偏移与可选间隔自动同步 |
| **事件提醒** | 新建事件倒计时，到点通知与震动（通知音跟随系统），支持每天 / 每周 / 每月 / 工作日重复，可稍后提醒，重启后由闹钟与开机广播恢复 |
| **时间源管理** | 全部时间源同一张表，可排序、编辑态删除、隐藏与新增自定义源，顺序与隐藏集持久化 |
| **悬浮窗** | 三种样式：透明穿透胶囊 / 深色玻璃胶囊 / 5×7 点阵数字；可拖拽、可锁定、位置记忆；可设背景与文字色、字号字重与自定义字体；外圈动态流光边与柔光晕可自定义颜色、范围、速度与混色；首页右下角液态玻璃浮钮一键开关，长按直达外观页 |
| **超级岛** | 原生写 `miui.focus.param`，跳过模块转发；岛上显示到秒，毫秒交给悬浮窗；可换图标、自定义左右通知内容 |
| **外观** | 主题（浅色/深色/跟随系统）、Mount 主题取色、页面壁纸、语言、界面缩放；悬浮底栏、液态玻璃与模糊开关；悬浮窗字体、字号、字重与导入字体 |
| **其他** | 首次启动引导、配置导出/导入、引用项目与许可证清单、更新日志、隐私协议、应用日志导出、捐赠与反馈入口、电池优化白名单与自启动引导 |

> 毫秒级精度的现实边界：网络往返、服务器响应、系统调度都会吃掉几毫秒到几十毫秒。
> 悬浮窗显示的是本机推算时间，真实误差取决于所选时间源和你的网络，抢购请预留余量。

## 截图

| 时间 | 时间源管理 | 设置 |
| --- | --- | --- |
| <img src="docs/screenshots/time.png" width="230" /> | <img src="docs/screenshots/sources.png" width="230" /> | <img src="docs/screenshots/settings.png" width="230" /> |

| 显示 | 启动浮钮 | 超级岛 |
| --- | --- | --- |
| <img src="docs/screenshots/display_page.png" width="230" /> | <img src="docs/screenshots/fab_page.png" width="230" /> | <img src="docs/screenshots/island_page.png" width="230" /> |

| 外观与样式 | 透明穿透胶囊 | 深色玻璃胶囊 |
| --- | --- | --- |
| <img src="docs/screenshots/overlay_page.png" width="230" /> | <img src="docs/screenshots/overlay_pill.png" width="230" /> | <img src="docs/screenshots/overlay_glass.png" width="230" /> |

| 点阵数字 |  |  |
| --- | --- | --- |
| <img src="docs/screenshots/overlay_dot.png" width="230" /> |  |  |

## 技术栈

- **Kotlin + Jetpack Compose**，图标以 Miuix 可变符号为主，少量 Material Icons Rounded（`compose.materialIconsExtended`）
- **[Miuix](https://github.com/compose-miuix-ui/miuix)** `0.9.5-rc04`：UI、Preference、Nav、Icons、Glass、Blur、Material
- **液态玻璃底栏**：移植自 Miuix 官方示例（源自 [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)）
- **[hyperisland_kit](https://github.com/d4viddf/HyperIslandToolKit)** `0.4.5`：构 `miui.focus.param`
- **[ZXing](https://github.com/zxing/zxing)** `3.5.4`：捐赠收款二维码本地生成（纯 Java 核心包，不联网）
- **AboutLibraries**：编译期扫描依赖生成许可证清单
- minSdk 26 / targetSdk 37 / JDK 21

## 构建

需要 JDK 21 与 Android SDK（compileSdk 37）。

```bash
git clone https://github.com/Killstar1124/PreciseClock.git
cd PreciseClock
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleDebug
```

产物在 `app/build/outputs/apk/debug/app-debug.apk`。GitHub Actions 每次 push 也会构建一份，见
[Actions](https://github.com/Killstar1124/PreciseClock/actions)。

## 权限说明

| 权限 | 用途 |
| --- | --- |
| `INTERNET` / `ACCESS_NETWORK_STATE` | 校时请求、判断网络可用 |
| `SYSTEM_ALERT_WINDOW` | 悬浮时钟绘制在其它应用上层；**不具备读屏能力** |
| `POST_NOTIFICATIONS` | 事件提醒、超级岛状态与前台服务常驻通知 |
| `VIBRATE` | 到点提醒震动 |
| `USE_EXACT_ALARM`（`SCHEDULE_EXACT_ALARM` 仅 ≤32） | 到点精确闹钟，进程被回收后仍能响 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | 后台维持校时与悬浮窗 |
| `RECEIVE_BOOT_COMPLETED` | 开机后重建已排闹钟与悬浮状态 |
| `REQUEST_INSTALL_PACKAGES` | 安装应用内下载的更新包 |

本应用不收集、不上传任何个人信息，不集成统计/广告/崩溃 SDK。完整条款见应用内「隐私协议」。

## 目录

```
app/src/main/java/com/eta/preciseclock/
├── MainActivity.kt           # 路由、外壳、顶栏与页面分发
├── PreciseClockApp.kt       # Application 入口与全局初始化
├── CrashReporter.kt        # 未捕获异常落盘日志
├── LocaleHelper.kt          # 界面语言跟随与切换
├── data/
│   ├── Prefs.kt             # 全部偏好项（SharedPreferences）
│   ├── Events.kt            # 事件倒计时存储
│   ├── Changelog.kt         # 应用内更新日志数据源
│   ├── Privacy.kt          # 隐私协议文本
│   ├── OpenRequest.kt       # 外部跳转与打开请求
│   └── Updater.kt           # 版本检查与更新包下载安装
├── time/
│   ├── Time.kt              # 时间源定义、校时与偏移计算
│   ├── Sntp.kt             # NTP 报文校时
│   ├── AutoSync.kt         # 可选间隔自动同步
│   ├── EventReminder.kt     # 事件倒计时与到点提醒排程
│   ├── ReminderAlarms.kt    # 精确闹钟登记与取消
│   ├── ReminderReceiver.kt  # 闹钟与通知点击接收
│   └── BootReceiver.kt      # 开机恢复闹钟
├── overlay/
│   ├── OverlayService.kt    # 悬浮窗前台服务与可见性闸门
│   ├── IslandService.kt      # 超级岛前台服务
│   ├── BorderFlowView.kt     # 流光描边与柔光晕层
│   └── DotClockView.kt       # 点阵数字视图
└── ui/
    ├── TimePage.kt          # 首页时间、事件与操作
    ├── OverlayPage.kt      # 显示方式、显示内容与后台保活
    ├── OverlayWindowPage.kt # 悬浮窗权限、交互与位置
    ├── OverlayAppearancePage.kt # 样式、描边光效与字体
    ├── IslandPage.kt        # 超级岛开关、图标与通知内容
    ├── FabPage.kt           # 启动浮钮外观、图标材质与位置
    ├── SettingsPage.kt      # 主题、底栏、语言、缩放与数据
    ├── AboutPage.kt         # 项目、支持与反馈、版本信息
    ├── EventPage.kt / TimeSourcePage.kt / CustomSourcePage.kt / CreditsPage.kt
    ├── OnboardingPage.kt     # 首次启动引导
    ├── GlassLaunchButton.kt  # 首页玻璃浮钮组件
    ├── OverlayToggle.kt      # 悬浮窗开关共用逻辑
    ├── LiquidGlassBottomBar.kt + liquid/  # 液态玻璃底栏
    └── AppIcons.kt / ColorPicker.kt / FontPicker.kt / ... # 图标、取色、字体等通用件
```

## 已知限制

- 液态玻璃底栏在「走秒文本带毫秒」的页面上会每帧重绘，整页捕获层随之每帧重录，低端机可能掉帧。
- 超级岛刷新受系统焦点通知管线节流，无法做到毫秒级，毫秒显示请用悬浮窗。
- 点阵样式只支持等宽数字，非数字字符会按等宽格子排布。

## 许可证

[Apache License 2.0](LICENSE)。

液态玻璃底栏的移植来源为 Apache-2.0 的 Miuix 示例与 AndroidLiquidGlass；请勿混入 GPL/AGPL
（KernelSU、HyperNavBar）代码，否则本项目的许可需要相应变更。

## 致谢

- [Miuix](https://github.com/compose-miuix-ui/miuix) — HyperOS 风格组件库
- [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) — 液态玻璃原语
- [KernelSU](https://github.com/tiann/KernelSU) — 悬浮底栏形态参考
- [HyperIslandToolKit](https://github.com/d4viddf/HyperIslandToolKit) — 超级岛参数构造
- [AboutLibraries](https://github.com/mikepenz/AboutLibraries) — 许可证清单
