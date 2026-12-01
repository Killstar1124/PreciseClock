package com.eta.preciseclock.ui

// 图标统一入口：可在 miuix 内置 Symbol（默认）与三套第三方线性集 Lucide / Tabler / Heroicons 之间切换。
// 第三方集由社区转译为 KMP ImageVector；某套没有合适对应时，回退到 miuix Symbol / Material Rounded。
// currentPack 由 MainActivity 从 Prefs 注入；切换图标集后 recreate() 重建，getter 每次按当前集解析。

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Annotation
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Background
import top.yukonga.miuix.kmp.icon.symbol.Book
import top.yukonga.miuix.kmp.icon.symbol.Bookmark
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.CloudFill
import top.yukonga.miuix.kmp.icon.symbol.ConnectionSpeed
import top.yukonga.miuix.kmp.icon.symbol.Data
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FileDownloads
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.IcSmallWindow
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.Messages
import top.yukonga.miuix.kmp.icon.symbol.Months
import top.yukonga.miuix.kmp.icon.symbol.MoveFile
import top.yukonga.miuix.kmp.icon.symbol.MyDevice
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Recent
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.RotateLeft
import top.yukonga.miuix.kmp.icon.symbol.Schedule
import top.yukonga.miuix.kmp.icon.symbol.ScreenSize
import top.yukonga.miuix.kmp.icon.symbol.Security2
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Sidebar
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.icon.symbol.Timer
import top.yukonga.miuix.kmp.icon.symbol.UploadCloud
import top.yukonga.miuix.kmp.icon.symbol.WorldClock
import top.yukonga.miuix.kmp.icon.symbol.ZoomOut
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector

// 第三方线性图标集（社区转译 KMP ImageVector）
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.*
import com.composables.icons.tabler.Tabler
import com.composables.icons.tabler.outline.*
import com.composables.icons.heroicons.Heroicons
import com.composables.icons.heroicons.outline.*

object AppIcons {
    /** 当前图标集：symbol / lucide / tabler / heroicons */
    var currentPack: String = "symbol"

    private fun sym(s: () -> VariableSymbol): ImageVector =
        s().toImageVector(weight = SymbolWeights.Demibold, defaultSize = 24.dp)

    // ---- miuix Symbol / Material 回退图标 ----
    private val fLayout = sym { MiuixIcons.Symbol.GridView }
    private val fPalette = sym { MiuixIcons.Symbol.Theme }
    private val fPaintBucket = sym { MiuixIcons.Symbol.Background }
    private val fType = sym { MiuixIcons.Symbol.Annotation }
    private val fBold = Icons.Rounded.FormatBold
    private val fTextScale = sym { MiuixIcons.Symbol.ScreenSize }
    private val fFileDown = sym { MiuixIcons.Symbol.FileDownloads }
    private val fLayers = sym { MiuixIcons.Symbol.Layers }
    private val fBlinds = sym { MiuixIcons.Symbol.Sidebar }
    private val fImage = sym { MiuixIcons.Symbol.Image }
    private val fAppWindow = sym { MiuixIcons.Symbol.IcSmallWindow }
    private val fSmartphone = sym { MiuixIcons.Symbol.MyDevice }
    private val fLock = sym { MiuixIcons.Symbol.Lock }
    private val fSun = Icons.Rounded.LightMode
    private val fMove = sym { MiuixIcons.Symbol.MoveFile }
    private val fBookmark = sym { MiuixIcons.Symbol.Bookmark }
    private val fRotateCcw = sym { MiuixIcons.Symbol.RotateLeft }
    private val fClose = sym { MiuixIcons.Symbol.Close1 }
    private val fX = sym { MiuixIcons.Symbol.Delete }
    private val fEdit = sym { MiuixIcons.Symbol.Edit }
    private val fCheck = sym { MiuixIcons.Symbol.Ok }
    private val fClock = sym { MiuixIcons.Symbol.Schedule }
    private val fCalendarClock = sym { MiuixIcons.Symbol.Months }
    private val fTimer = sym { MiuixIcons.Symbol.Timer }
    private val fRadio = sym { MiuixIcons.Symbol.WorldClock }
    private val fRefresh = sym { MiuixIcons.Symbol.Refresh }
    private val fServer = sym { MiuixIcons.Symbol.CloudFill }
    private val fGauge = sym { MiuixIcons.Symbol.ConnectionSpeed }
    private val fDatabase = sym { MiuixIcons.Symbol.Data }
    private val fGithub = Icons.Rounded.Code
    private val fHistory = sym { MiuixIcons.Symbol.Recent }
    private val fShieldCheck = sym { MiuixIcons.Symbol.Security2 }
    private val fLibrary = sym { MiuixIcons.Symbol.Book }
    private val fMessage = sym { MiuixIcons.Symbol.Messages }
    private val fHeart = sym { MiuixIcons.Symbol.Favorites }
    private val fLink = sym { MiuixIcons.Symbol.Link }
    private val fUpload = sym { MiuixIcons.Symbol.UploadCloud }
    private val fSettings = sym { MiuixIcons.Symbol.Settings }
    private val fInfo = sym { MiuixIcons.Symbol.Info }
    private val fBack = sym { MiuixIcons.Symbol.Back }
    private val fChevronRight = sym { MiuixIcons.Symbol.ChevronForward }
    private val fDownload = sym { MiuixIcons.Symbol.Download }
    private val fZoomOut = sym { MiuixIcons.Symbol.ZoomOut }

    private fun pick(
        fallback: ImageVector,
        luc: ImageVector? = null,
        tab: ImageVector? = null,
        her: ImageVector? = null
    ): ImageVector = when (currentPack) {
        "lucide" -> luc ?: fallback
        "tabler" -> tab ?: fallback
        "heroicons" -> her ?: fallback
        else -> fallback
    }

    // 显示与样式
    val layout: ImageVector get() = pick(fLayout, Lucide.LayoutGrid, Tabler.Outline.LayoutGrid, Heroicons.Outline.Squares2x2)
    val palette: ImageVector get() = pick(fPalette, Lucide.Palette, Tabler.Outline.Palette, Heroicons.Outline.Swatch)
    val paintBucket: ImageVector get() = pick(fPaintBucket, Lucide.PaintBucket, Tabler.Outline.ColorFilter, Heroicons.Outline.PaintBrush)
    val type: ImageVector get() = pick(fType, Lucide.Type)
    val bold: ImageVector get() = pick(fBold, Lucide.Bold, Tabler.Outline.Bold, Heroicons.Outline.Bold)
    val textScale: ImageVector get() = pick(fTextScale, Lucide.Scaling, Tabler.Outline.Resize, Heroicons.Outline.ArrowsPointingOut)
    val fileDown: ImageVector get() = pick(fFileDown, Lucide.FileDown, Tabler.Outline.Download, Heroicons.Outline.ArrowDownTray)
    val layers: ImageVector get() = pick(fLayers, Lucide.Layers, Tabler.Outline.Stack, Heroicons.Outline.RectangleStack)
    val blinds: ImageVector get() = pick(fBlinds, Lucide.PanelLeft, her = Heroicons.Outline.ViewColumns)
    val image: ImageVector get() = pick(fImage, Lucide.Image, Tabler.Outline.Photo, Heroicons.Outline.Photo)

    // 设备与展示
    val appWindow: ImageVector get() = pick(fAppWindow, Lucide.AppWindow, Tabler.Outline.AppWindow, Heroicons.Outline.RectangleGroup)
    val smartphone: ImageVector get() = pick(fSmartphone, Lucide.Smartphone, Tabler.Outline.DeviceMobile, Heroicons.Outline.DevicePhoneMobile)
    val lock: ImageVector get() = pick(fLock, Lucide.Lock, Tabler.Outline.Lock, Heroicons.Outline.LockClosed)
    val sun: ImageVector get() = pick(fSun, Lucide.Sun, Tabler.Outline.Sun, Heroicons.Outline.Sun)
    val move: ImageVector get() = pick(fMove, Lucide.Move)
    val bookmark: ImageVector get() = pick(fBookmark, Lucide.Bookmark, Tabler.Outline.Bookmark, Heroicons.Outline.Bookmark)
    val rotateCcw: ImageVector get() = pick(fRotateCcw, Lucide.RotateCcw, Tabler.Outline.Rotate, Heroicons.Outline.ArrowUturnLeft)
    val close: ImageVector get() = pick(fClose, Lucide.X, Tabler.Outline.X, Heroicons.Outline.XMark)
    val x: ImageVector get() = pick(fX, Lucide.Trash2, her = Heroicons.Outline.Trash)
    val edit: ImageVector get() = pick(fEdit, Lucide.Pencil, Tabler.Outline.Pencil, Heroicons.Outline.Pencil)
    val check: ImageVector get() = pick(fCheck, Lucide.Check, Tabler.Outline.Check, Heroicons.Outline.Check)

    // 时间与同步
    val clock: ImageVector get() = pick(fClock, Lucide.Clock3, Tabler.Outline.Clock, Heroicons.Outline.Clock)
    val calendarClock: ImageVector get() = pick(fCalendarClock, Lucide.CalendarClock, Tabler.Outline.CalendarClock, Heroicons.Outline.Calendar)
    val timer: ImageVector get() = pick(fTimer, Lucide.Timer, Tabler.Outline.Stopwatch, Heroicons.Outline.Clock)
    val radio: ImageVector get() = pick(fRadio, Lucide.Globe, Tabler.Outline.Globe, Heroicons.Outline.GlobeAlt)
    val refresh: ImageVector get() = pick(fRefresh, Lucide.RefreshCw, Tabler.Outline.Reload, Heroicons.Outline.ArrowPath)
    val server: ImageVector get() = pick(fServer, Lucide.Cloud, Tabler.Outline.Cloud, Heroicons.Outline.Cloud)
    val gauge: ImageVector get() = pick(fGauge, Lucide.Gauge, Tabler.Outline.Gauge, Heroicons.Outline.ChartBar)
    val database: ImageVector get() = pick(fDatabase, Lucide.Database, Tabler.Outline.Database, Heroicons.Outline.CircleStack)

    // 关于与信息
    val github: ImageVector get() = fGithub
    val history: ImageVector get() = pick(fHistory, Lucide.History, Tabler.Outline.History)
    val shieldCheck: ImageVector get() = pick(fShieldCheck, Lucide.ShieldCheck, Tabler.Outline.ShieldCheck, Heroicons.Outline.ShieldCheck)
    val library: ImageVector get() = pick(fLibrary, Lucide.BookOpen, her = Heroicons.Outline.BookOpen)
    val message: ImageVector get() = pick(fMessage, Lucide.MessageSquare, Tabler.Outline.MessageCircle, Heroicons.Outline.ChatBubbleLeft)
    val heart: ImageVector get() = pick(fHeart, Lucide.Heart, Tabler.Outline.Heart, Heroicons.Outline.Heart)
    val link: ImageVector get() = pick(fLink, Lucide.Link, Tabler.Outline.Link, Heroicons.Outline.Link)
    val upload: ImageVector get() = pick(fUpload, Lucide.CloudUpload, Tabler.Outline.CloudUpload, Heroicons.Outline.CloudArrowUp)
    val settings: ImageVector get() = pick(fSettings, Lucide.Settings, Tabler.Outline.Settings, Heroicons.Outline.Cog6Tooth)
    val info: ImageVector get() = pick(fInfo, Lucide.Info, Tabler.Outline.Note, Heroicons.Outline.InformationCircle)
    val back: ImageVector get() = pick(fBack, Lucide.ArrowLeft, Tabler.Outline.ArrowLeft, Heroicons.Outline.ArrowLeft)
    val chevronRight: ImageVector get() = pick(fChevronRight, Lucide.ChevronRight, Tabler.Outline.ChevronRight, Heroicons.Outline.ChevronRight)
    val download: ImageVector get() = pick(fDownload, Lucide.Download, Tabler.Outline.Download, Heroicons.Outline.ArrowDownTray)
    val zoomOut: ImageVector get() = pick(fZoomOut, Lucide.ZoomOut, Tabler.Outline.ZoomOut, Heroicons.Outline.MagnifyingGlassMinus)
}
