package com.chuckiefan.somnipap.cli.biz.action

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.query.EventPage

/** 事件列表渲染(纯函数,便于测试) */
class RenderEventsAction {
    fun render(page: EventPage): List<String> {
        val lines = ArrayList<String>()
        lines += "事件 ${page.total} 条(截断:${if (page.truncated) "是" else "否"})"
        page.events.forEach { event ->
            val duration = event.durationSeconds?.let { "${it.toInt()} 秒" } ?: "-"
            lines += "  ${event.occurredAt.toLocalTime()}  ${labelOf(event.type)}  $duration"
        }
        return lines
    }

    /* 事件类型中文名 */
    private fun labelOf(type: RespiratoryEventType): String = when (type) {
        RespiratoryEventType.OBSTRUCTIVE_APNEA -> "阻塞型呼吸暂停"
        RespiratoryEventType.CENTRAL_APNEA -> "中枢型呼吸暂停"
        RespiratoryEventType.HYPOPNEA -> "低通气"
        RespiratoryEventType.CHEYNE_STOKES -> "陈-施呼吸周期"
        RespiratoryEventType.UNCLASSIFIED_APNEA -> "未分类呼吸暂停"
    }
}
