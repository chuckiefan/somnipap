package com.chuckiefan.somnipap.core.query

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import java.time.LocalDate

/** 事件列表查询入参(按类型过滤可省;limit 截断,offset 续页) */
data class EventQuery(
    /** 治疗日(正午切分) */
    val sessionDate: LocalDate,
    /** 类型过滤;null 不过滤 */
    val type: RespiratoryEventType? = null,
    /** 返回条数上限 */
    val limit: Int,
    /** 起始偏移(续页) */
    val offset: Int = 0,
)
