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
| **校时** | 系统时间 / 电商 / 银行 / 自定义接口，HTTP 抓时间戳，按往返延迟补偿；支持自定义固定偏移 |
| **事件提醒** | 新建事件倒计时，到点通知、震动与提示音，支持每天 / 每周 / 每月 / 工作日重复，可稍后提醒 |
| **时间源管理** | 全部时间源同一张表，可上移下移排序、编辑态删除，顺序持久化 |
| **悬浮窗** | 三种样式：透明穿透胶囊 / 深色玻璃胶囊 / 5×7 点阵数字；可拖拽、可锁定、可设背景与文字色、自定义字体；外圈动态流光边与柔光晕可自定义颜色、范围和速度；首页右下角液态玻璃浮钮一键开关，长按直达外观页 |
| **超级岛** | 原生写 `miui.focus.param`，跳过模块转发；岛上显示到秒，毫秒交给悬浮窗 |
| **外观** | 主题（浅色/深色/跟随系统）、Monet 取色、页面背景、界面缩放、液态玻璃强度分档 |
| **其他** | 首次启动引导、配置导出/导入、引用项目与许可证清单、更新日志、隐私协议、电池优化白名单与自启动引导 |

> 毫秒级精度的现实边界：网络往返、服务器响应、系统调度都会吃掉几毫秒到几十毫秒。
> 悬浮窗显示的是本机推算时间，真实误差取决于所选时间源和你的网络，抢购请预留余量。

## 截图

| 时间 | 时间源管理 | 设置 |
| --- | --- | --- |
| <img src="docs/screenshots/time.png" width="230" /> | <img src="docs/screenshots/sources.png" width="230" /> | <img src="docs/screenshots/settings.png" width="230" /> |

| 悬浮窗（点阵） | 悬浮窗（深色玻璃胶囊） | 悬浮窗设置页 |
| --- | --- | --- |
| <img src="docs/screenshots/overlay_dot.png" width="230" /> | <img src="docs/screenshots/overlay_glass.png" width="230" /> | <img src="docs/screenshots/overlay_page.png" width="230" /> |

## 技术栈

- **Kotlin + Jetpack Compose**，Material Symbols Rounded 图标集（`compose.materialIconsExtended`）
- **[Miuix](https://github.com/compose-miuix-ui/miuix)** `0.9.5-rc04`：UI、Preference、Nav、Icons、Glass、Blur、Material
- **液态玻璃底栏**：移植自 Miuix 官方示例（源自 [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)）
- **[hyperisland_kit](https://github.com/d4viddf/HyperIslandToolKit)** `0.4.5`：构 `miui.focus.param`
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
| `POST_NOTIFICATIONS` | 超级岛状态、前台服务常驻通知 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | 后台维持校时与悬浮窗 |

本应用不收集、不上传任何个人信息，不集成统计/广告/崩溃 SDK。完整条款见应用内「隐私协议」。

## 目录

```
app/src/main/java/com/eta/preciseclock/
├── MainActivity.kt          # 路由、外壳、顶栏、更新日志与隐私协议文本
├── data/Prefs.kt             # 全部偏好项（SharedPreferences）
├── time/Time.kt             # 时间源定义、校时、偏移计算
├── time/EventReminder.kt    # 事件倒计时与到点提醒排程
├── overlay/                 # 悬浮窗 / 点阵视图 / 超级岛
└── ui/                      # 各页面、图标别名、液态玻璃底栏、首次引导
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
