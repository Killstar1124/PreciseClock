package com.eta.preciseclock.ui

// 图标统一入口：全部使用 Material Symbols Rounded（官方图标集，filled 圆角，
// 笔画粗细与尺寸全部一致），来源是 compose.materialIconsExtended，无需外部资源。
// 之前 Miuix 那套 linear 图标混着字体类（Th1/Th4）用，风格确实割裂。

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Window
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.ui.graphics.vector.ImageVector

object AppIcons {
    // 显示与样式
    val layout: ImageVector get() = Icons.Rounded.Dashboard
    val palette: ImageVector get() = Icons.Rounded.Palette
    val paintBucket: ImageVector get() = Icons.Rounded.FormatColorFill
    val type: ImageVector get() = Icons.Rounded.TextFields
    val bold: ImageVector get() = Icons.Rounded.FormatBold
    val textScale: ImageVector get() = Icons.Rounded.FormatSize
    val fileDown: ImageVector get() = Icons.Rounded.FileDownload
    val layers: ImageVector get() = Icons.Rounded.Layers
    val blinds: ImageVector get() = Icons.Rounded.Window
    val image: ImageVector get() = Icons.Rounded.Image

    // 设备与展示
    val appWindow: ImageVector get() = Icons.Rounded.PictureInPictureAlt
    val smartphone: ImageVector get() = Icons.Rounded.PhoneAndroid
    val lock: ImageVector get() = Icons.Rounded.Lock
    val sun: ImageVector get() = Icons.Rounded.LightMode
    val sunMoon: ImageVector get() = Icons.Rounded.DarkMode
    val move: ImageVector get() = Icons.Rounded.OpenWith
    val bookmark: ImageVector get() = Icons.Rounded.BookmarkBorder
    val rotateCcw: ImageVector get() = Icons.Rounded.RestartAlt
    val pointer: ImageVector get() = Icons.Rounded.TouchApp
    val close: ImageVector get() = Icons.Rounded.Close
    val x: ImageVector get() = Icons.Rounded.Delete
    val edit: ImageVector get() = Icons.Rounded.Edit
    val check: ImageVector get() = Icons.Rounded.Check

    // 时间与同步
    val clock: ImageVector get() = Icons.Rounded.AccessTime
    val calendarClock: ImageVector get() = Icons.Rounded.CalendarMonth
    val timer: ImageVector get() = Icons.Rounded.Timer
    val radio: ImageVector get() = Icons.Rounded.Public
    val refresh: ImageVector get() = Icons.Rounded.Refresh
    val server: ImageVector get() = Icons.Rounded.Cloud
    val gauge: ImageVector get() = Icons.Rounded.Speed
    val database: ImageVector get() = Icons.Rounded.Storage

    // 关于与信息
    val github: ImageVector get() = Icons.Rounded.Code
    val history: ImageVector get() = Icons.Rounded.History
    val shieldCheck: ImageVector get() = Icons.Rounded.VerifiedUser
    val library: ImageVector get() = Icons.Rounded.MenuBook
    val message: ImageVector get() = Icons.Rounded.ChatBubbleOutline
    val link: ImageVector get() = Icons.Rounded.Link
    val upload: ImageVector get() = Icons.Rounded.FileUpload
    val settings: ImageVector get() = Icons.Rounded.Tune
    val info: ImageVector get() = Icons.Rounded.Info
    val back: ImageVector get() = Icons.Rounded.ArrowBack
    val chevronRight: ImageVector get() = Icons.Rounded.ChevronRight
    val download: ImageVector get() = Icons.Rounded.FileDownload
    val zoomOut: ImageVector get() = Icons.Rounded.ZoomOutMap
}
