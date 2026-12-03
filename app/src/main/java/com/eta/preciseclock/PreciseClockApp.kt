package com.eta.preciseclock

import android.app.Application
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.time.AutoSync
import com.eta.preciseclock.time.Clock
import com.eta.preciseclock.time.Sources

/**
 * 进程入口。
 *
 * 自动同步放在这里，而不是某个页面里：
 * 之前写在 TimePage 的 LaunchedEffect 中，只有停留在「时间」页时才跑，
 * 一切到别的页签、二级页或退到后台就中断，看起来就是「自动同步没用」。
 * 放到 Application 后，只要进程活着就会按间隔同步。
 */
class PreciseClockApp : Application() {

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        Sources.loadCustom(this)
        com.eta.preciseclock.data.Events.load(this)
        // 读回各时间源的校准结果，并把显示切到设置里选中的那个源
        Clock.init(this, Prefs.get(this).sourceId)
        AutoSync.start(this)
        // 进程每次起来都重排一次到点提醒：闹钟靠系统调度，不靠进程常驻
        com.eta.preciseclock.time.ReminderAlarms.reschedule(this)
    }
}
