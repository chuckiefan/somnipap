package com.chuckiefan.somnipap.store.biz.param

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import java.time.LocalDate

/** 事件列表查询参数 */
data class EventQueryParam(
    val sessionDate: LocalDate,
    /** 类型过滤;null 不过滤 */
    val type: RespiratoryEventType?,
    /** 返回条数上限 */
    val limit: Int,
)
