package com.preciseclock.lh.ui

// 图标统一入口：只使用 miuix 内置 Symbol（HyperOS 设计语言），不再提供第三方图标集切换。
//
// 以前 miuix 里没有近似字形时会退回 Material Rounded，为此引了整个 materialIconsExtended，
// 而全项目其实只用到 4 个字形。这 4 个改为按 Material 原始路径自绘，依赖整个去掉：
// 少一个大 AAR，debug 构建与增量编译都跟着变快，图标风格仍与其余 Material 字形一致。

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Annotation
import top.yukonga.miuix.kmp.icon.symbol.Alarm
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Background
import top.yukonga.miuix.kmp.icon.symbol.Bookmark
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.CloudFill
import top.yukonga.miuix.kmp.icon.symbol.ConnectionSpeed
import top.yukonga.miuix.kmp.icon.symbol.Data
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.DisplayBrightness
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.Error2
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FileDownloads
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.IcSmallWindow
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.Merge
import top.yukonga.miuix.kmp.icon.symbol.Messages
import top.yukonga.miuix.kmp.icon.symbol.Months
import top.yukonga.miuix.kmp.icon.symbol.MoveFile
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.OpenWithOtherApp
import top.yukonga.miuix.kmp.icon.symbol.PptNotes
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Reply
import top.yukonga.miuix.kmp.icon.symbol.ReplyAll
import top.yukonga.miuix.kmp.icon.symbol.Report
import top.yukonga.miuix.kmp.icon.symbol.Save
import top.yukonga.miuix.kmp.icon.symbol.Schedule
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.ScreenMirroring
import top.yukonga.miuix.kmp.icon.symbol.ScreenSize
import top.yukonga.miuix.kmp.icon.symbol.Security2
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Sidebar
import top.yukonga.miuix.kmp.icon.symbol.Tags
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.icon.symbol.Timer
import top.yukonga.miuix.kmp.icon.symbol.Translate
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.icon.symbol.UploadCloud
import top.yukonga.miuix.kmp.icon.symbol.Waiting
import top.yukonga.miuix.kmp.icon.symbol.WorldClock
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector

object AppIcons {

    private fun sym(s: () -> VariableSymbol): ImageVector =
        s().toImageVector(weight = SymbolWeights.Demibold, defaultSize = 24.dp)

    /**
     * 用 Material 的 24×24 路径数据自绘一个图标。
     * 与 Material 官方图标生成器的做法一致：addPathNodes 解析路径串，单色填充。
     * 尺寸固定 24dp，与 miuix Symbol 的默认尺寸对齐，混排时视觉重量一致。
     */
    private fun vector(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            addPath(
                pathData = addPathNodes(pathData),
                fill = SolidColor(Color.Black)
            )
        }.build()

    // ---- 自绘字形（原 Material Rounded，路径取自 Material 图标源） ----
    private val PLAY_PATH = "M8,5v14l11,-7z"
    private val STOP_PATH = "M6,6h12v12H6z"
    private val BOLD_PATH = "M15.6,10.79c0.97,-0.67 1.65,-1.77 1.65,-2.79 0,-2.26 -1.75,-4 -4,-4H7v14h7.04c2.09,0 3.71,-1.7 3.71,-3.79 0,-1.52 -0.86,-2.82 -2.15,-3.42zM10,7.5h3c0.83,0 1.5,0.67 1.5,1.5s-0.67,1.5 -1.5,1.5h-3v-3zM13.5,15.5H10v-3h3.5c0.83,0 1.5,0.67 1.5,1.5s-0.67,1.5 -1.5,1.5z"
    private val SUN_PATH = "M12,7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5 5,-2.24 5,-5 -2.24,-5 -5,-5zM2,13h2c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H2c-0.55,0 -1,0.45 -1,1s0.45,1 1,1zM20,13h2c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1h-2c-0.55,0 -1,0.45 -1,1s0.45,1 1,1zM11,2v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1V2c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1zM11,20v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1v-2c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1zM5.99,4.58c-0.39,-0.39 -1.03,-0.39 -1.41,0 -0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0s0.39,-1.03 0,-1.41L5.99,4.58zM18.36,16.95c-0.39,-0.39 -1.03,-0.39 -1.41,0 -0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0 0.39,-0.39 0.39,-1.03 0,-1.41l-1.06,-1.06zM19.42,5.99c0.39,-0.39 0.39,-1.03 0,-1.41 -0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0l1.06,-1.06zM7.05,18.36c0.39,-0.39 0.39,-1.03 0,-1.41 -0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0l1.06,-1.06z"

    // ---- miuix Symbol / Material 图标 ----
    private val fLayout = sym { MiuixIcons.Symbol.GridView }
    private val fPalette = sym { MiuixIcons.Symbol.Theme }
    private val fPaintBucket = sym { MiuixIcons.Symbol.Background }
    private val fType = sym { MiuixIcons.Symbol.Annotation }
    private val fBold = vector("FormatBold", BOLD_PATH)
    private val fTextScale = sym { MiuixIcons.Symbol.ScreenSize }
    private val fFileDown = sym { MiuixIcons.Symbol.FileDownloads }
    private val fLayers = sym { MiuixIcons.Symbol.Layers }
    private val fBlinds = sym { MiuixIcons.Symbol.Sidebar }
    private val fImage = sym { MiuixIcons.Symbol.Image }
    private val fAppWindow = sym { MiuixIcons.Symbol.IcSmallWindow }
    private val fLock = sym { MiuixIcons.Symbol.Lock }
    private val fSun = vector("LightMode", SUN_PATH)
    private val fMove = sym { MiuixIcons.Symbol.MoveFile }
    private val fBookmark = sym { MiuixIcons.Symbol.Bookmark }
    private val fClose = sym { MiuixIcons.Symbol.Close1 }
    private val fX = sym { MiuixIcons.Symbol.Delete }
    private val fEdit = sym { MiuixIcons.Symbol.Edit }
    private val fCheck = sym { MiuixIcons.Symbol.Ok }
    private val fClock = sym { MiuixIcons.Symbol.Schedule }
    private val fCalendarClock = sym { MiuixIcons.Symbol.Months }
    private val fTimer = sym { MiuixIcons.Symbol.Timer }
    private val fAlarm = sym { MiuixIcons.Symbol.Alarm }
    private val fGlobe = sym { MiuixIcons.Symbol.WorldClock }
    private val fHourglass = sym { MiuixIcons.Symbol.Waiting }
    private val fFlag = sym { MiuixIcons.Symbol.Tags }
    private val fRefresh = sym { MiuixIcons.Symbol.Refresh }
    private val fServer = sym { MiuixIcons.Symbol.CloudFill }
    private val fGauge = sym { MiuixIcons.Symbol.ConnectionSpeed }
    private val fDatabase = sym { MiuixIcons.Symbol.Data }
    private val fShieldCheck = sym { MiuixIcons.Symbol.Security2 }
    private val fMessage = sym { MiuixIcons.Symbol.Messages }
    private val fHeart = sym { MiuixIcons.Symbol.Favorites }
    private val fLink = sym { MiuixIcons.Symbol.Link }
    private val fUpload = sym { MiuixIcons.Symbol.UploadCloud }
    private val fSettings = sym { MiuixIcons.Symbol.Settings }
    private val fBack = sym { MiuixIcons.Symbol.Back }
    private val fChevronRight = sym { MiuixIcons.Symbol.ChevronForward }
    private val fDownload = sym { MiuixIcons.Symbol.Download }
    private val fTranslate = sym { MiuixIcons.Symbol.Translate }
    private val fBrightness = sym { MiuixIcons.Symbol.DisplayBrightness }
    private val fTune = sym { MiuixIcons.Symbol.Tune }
    private val fOpenApp = sym { MiuixIcons.Symbol.OpenWithOtherApp }
    private val fReply = sym { MiuixIcons.Symbol.Reply }
    private val fReplyAll = sym { MiuixIcons.Symbol.ReplyAll }
    private val fPptNotes = sym { MiuixIcons.Symbol.PptNotes }
    private val fNotes = sym { MiuixIcons.Symbol.Notes }
    private val fScreenMirroring = sym { MiuixIcons.Symbol.ScreenMirroring }
    private val fMerge = sym { MiuixIcons.Symbol.Merge }
    private val fError2 = sym { MiuixIcons.Symbol.Error2 }
    private val fReport = sym { MiuixIcons.Symbol.Report }
    private val fSave = sym { MiuixIcons.Symbol.Save }
    private val fShare = sym { MiuixIcons.Symbol.Share }
    private val fPlay = vector("PlayArrow", PLAY_PATH)
    private val fStop = vector("Stop", STOP_PATH)

    // 显示与样式
    val layout: ImageVector get() = fLayout
    val palette: ImageVector get() = fPalette
    val paintBucket: ImageVector get() = fPaintBucket
    val type: ImageVector get() = fType
    val bold: ImageVector get() = fBold
    val textScale: ImageVector get() = fTextScale
    val fileDown: ImageVector get() = fFileDown
    val layers: ImageVector get() = fLayers
    val blinds: ImageVector get() = fBlinds
    val image: ImageVector get() = fImage

    // 设备与展示
    val appWindow: ImageVector get() = fAppWindow
    val play: ImageVector get() = fPlay
    val stop: ImageVector get() = fStop
    val lock: ImageVector get() = fLock
    val sun: ImageVector get() = fSun
    val move: ImageVector get() = fMove
    val bookmark: ImageVector get() = fBookmark
    val close: ImageVector get() = fClose
    val x: ImageVector get() = fX
    val edit: ImageVector get() = fEdit
    val check: ImageVector get() = fCheck

    // 时间与同步
    val clock: ImageVector get() = fClock
    val calendarClock: ImageVector get() = fCalendarClock
    val timer: ImageVector get() = fTimer
    val alarm: ImageVector get() = fAlarm
    val globe: ImageVector get() = fGlobe
    /** 圆形表盘时钟（WorldClock），用于全屏时钟入口 */
    val worldClock: ImageVector get() = fGlobe
    val hourglass: ImageVector get() = fHourglass
    val flag: ImageVector get() = fFlag
    val refresh: ImageVector get() = fRefresh
    val server: ImageVector get() = fServer
    val gauge: ImageVector get() = fGauge
    val database: ImageVector get() = fDatabase

    // 关于与信息
    val shieldCheck: ImageVector get() = fShieldCheck
    val message: ImageVector get() = fMessage
    val heart: ImageVector get() = fHeart
    val link: ImageVector get() = fLink
    val upload: ImageVector get() = fUpload
    val settings: ImageVector get() = fSettings
    val back: ImageVector get() = fBack
    val chevronRight: ImageVector get() = fChevronRight
    val download: ImageVector get() = fDownload

    // 补充：语言 / 亮度 / 调校 / 打开外部应用
    val translate: ImageVector get() = fTranslate
    val brightness: ImageVector get() = fBrightness
    val tune: ImageVector get() = fTune
    val openApp: ImageVector get() = fOpenApp

    // 按标注图指定的专用映射
    val reply: ImageVector get() = fReply
    val replyAll: ImageVector get() = fReplyAll
    val pptNotes: ImageVector get() = fPptNotes
    val notes: ImageVector get() = fNotes
    // 与 hourglass 同一个 Symbol.Waiting，合并成一个入口，不再单列一份
    val waiting: ImageVector get() = fHourglass
    val screenMirroring: ImageVector get() = fScreenMirroring
    val merge: ImageVector get() = fMerge
    val error2: ImageVector get() = fError2
    val report: ImageVector get() = fReport
    val save: ImageVector get() = fSave
    val share: ImageVector get() = fShare
}
