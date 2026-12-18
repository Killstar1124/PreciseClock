package com.preciseclock.lh

import android.app.Application
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.time.AutoSync
import com.preciseclock.lh.time.Clock
import com.preciseclock.lh.time.Sources
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 进程入口。
 *
 * 自动同步放在这里，而不是某个页面里：
 * 之前写在 TimePage 的 LaunchedEffect 中，只有停留在「时间」页时才跑，
 * 一切到别的页签、二级页或退到后台就中断，看起来就是「自动同步没用」。
 * 放到 Application 后，只要进程活着就会按间隔同步。
 */
class PreciseClockApp : Application() {

    /** 进程级后台任务作用域（捐赠名单每日刷新等一次性 IO）。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        // 进程入口里的每一步都兜住：这里抛出去等于「一打开就崩」，且用户连日志界面都打不开。
        // 每一步独立 try：某一步坏了不该把后面的（尤其自动同步）一起废掉。
        step("sources") { Sources.loadCustom(this) }
        // 首启时 Clock 尚未 init，事件目标存的是校准域时刻，此时不能归一化，
        // 否则会用系统墙钟误判过期；延后到 clock 之后由 normalizeAfterClock 补做。
        step("events") { com.preciseclock.lh.data.Events.load(this, normalize = false) }
        // 读回上次的一言：首页冷启动直接显示缓存句，缓存期内不再联网，避免几秒后跳变。
        step("poem") { com.preciseclock.lh.data.PoemStore.init(this) }
        // 捐赠名单：恢复磁盘缓存供页面立即显示，并在每天首次打开时异步拉取一次。
        step("donors") {
            com.preciseclock.lh.data.Donors.init(this)
            scope.launch { com.preciseclock.lh.data.Donors.refreshIfNewDay() }
        }
        // 系统「应用 → 语言」优先：用户在系统里显式选过语言就采用它。
        // 系统里没有显式选择时 systemLang 返回空串，此时绝不能回写 prefs——
        // 老版本用户的站内设置会被静默清成「跟随系统」。
        step("locale") {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                val sys = LocaleHelper.systemLang(this)
                val prefs = Prefs.get(this)
                if (sys.isNotEmpty() && sys != prefs.appLang) prefs.appLang = sys
            }
            // 后台组件（开机/定时提醒/磁贴）冷启动时不会走 Activity.attachBaseContext，
            // appLocale 会停在 null，通知/倒计时回退系统语言。这里按最终 appLang 初始化一次。
            LocaleHelper.initAppLocale(Prefs.get(this).appLang)
        }
        // 读回各时间源的校准结果，并把显示切到设置里选中的那个源
        step("clock") { Clock.init(this, Prefs.get(this).sourceId) }
        // 此时 offset 已读回，用校准域基准补做事件过期归一化（首启 load 时跳过了）。
        step("events-normalize") { com.preciseclock.lh.data.Events.normalizeAfterClock(this) }
        step("autosync") { AutoSync.start(this) }
        // 进程每次起来都重排一次到点提醒：闹钟靠系统调度，不靠进程常驻
        step("reminders") { com.preciseclock.lh.time.ReminderAlarms.reschedule(this) }
    }

    private fun step(tag: String, block: () -> Unit) {
        runCatching(block).onFailure { CrashReporter.note(this, "app/$tag", it) }
    }
}
