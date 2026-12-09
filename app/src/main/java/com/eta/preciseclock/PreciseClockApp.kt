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
        // 进程入口里的每一步都兜住：这里抛出去等于「一打开就崩」，且用户连日志界面都打不开。
        // 每一步独立 try：某一步坏了不该把后面的（尤其自动同步）一起废掉。
        step("sources") { Sources.loadCustom(this) }
        step("events") { com.eta.preciseclock.data.Events.load(this) }
        // 系统「应用 → 语言」优先：用户在系统里显式选过语言就采用它。
        // 系统里没有显式选择时 systemLang 返回空串，此时绝不能回写 prefs——
        // 老版本用户的站内设置会被静默清成「跟随系统」。
        step("locale") {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                val sys = LocaleHelper.systemLang(this)
                val prefs = Prefs.get(this)
                if (sys.isNotEmpty() && sys != prefs.appLang) prefs.appLang = sys
            }
        }
        // 读回各时间源的校准结果，并把显示切到设置里选中的那个源
        step("clock") { Clock.init(this, Prefs.get(this).sourceId) }
        step("autosync") { AutoSync.start(this) }
        // 进程每次起来都重排一次到点提醒：闹钟靠系统调度，不靠进程常驻
        step("reminders") { com.eta.preciseclock.time.ReminderAlarms.reschedule(this) }
    }

    private fun step(tag: String, block: () -> Unit) {
        runCatching(block).onFailure { CrashReporter.note(this, "app/$tag", it) }
    }
}
