package com.eta.preciseclock.time

/**
 * 已排闹钟清单的编码：一行一个 id，反斜杠与换行做转义。
 *
 * 为什么要单独存一张清单：闹钟是按事件 id 排的，事件一旦被删除，
 * 它就不在 [com.eta.preciseclock.data.Events.all] 里了，只按当前事件遍历就再也找不到这颗闹钟，
 * 只能等它到点自己触发——删掉的事件会白响一次，甚至把进程拉起来走一遍提醒流程。
 *
 * 这里刻意不依赖 Android 与 org.json：备份导入的事件 id 可以是任意字符串，
 * 转义规则必须是纯函数，才能在 JVM 上把「含换行 / 反斜杠 / 重复 id」这些情况测干净。
 */
internal object AlarmIdCodec {

    fun encode(ids: Collection<String>): String =
        ids.filter { it.isNotEmpty() }.joinToString("\n") { escape(it) }

    fun decode(raw: String?): Set<String> {
        if (raw.isNullOrEmpty()) return emptySet()
        val out = LinkedHashSet<String>()
        val line = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    'n' -> line.append('\n')
                    '\\' -> line.append('\\')
                    // 未知转义原样保留：手改过的存储内容不该让整张清单失效
                    else -> {
                        line.append(c)
                        line.append(next)
                    }
                }
                i += 2
            } else if (c == '\n') {
                if (line.isNotEmpty()) out += line.toString()
                line.setLength(0)
                i++
            } else {
                line.append(c)
                i++
            }
        }
        if (line.isNotEmpty()) out += line.toString()
        return out
    }

    private fun escape(s: String): String = buildString(s.length) {
        s.forEach { c ->
            when (c) {
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                else -> append(c)
            }
        }
    }
}
