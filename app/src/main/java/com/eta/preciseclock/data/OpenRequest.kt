package com.eta.preciseclock.data

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 「打开某条事件」的跨组件请求。
 *
 * 通知和超级岛都可能要求界面跳到事件页；Activity 冷启动拿到的 Intent 与
 * 热启动走的 onNewIntent 是两条路，统一投到同一个 Flow 里由界面消费。
 */
object OpenRequest {

    /** Intent extra 的键，也是通知里带的键 */
    const val EXTRA = "open_event"

    /** 待打开的事件 id；界面消费后置空 */
    val eventId = MutableStateFlow<String?>(null)
}
