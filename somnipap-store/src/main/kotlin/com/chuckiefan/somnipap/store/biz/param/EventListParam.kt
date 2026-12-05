package com.chuckiefan.somnipap.store.biz.param

import com.chuckiefan.somnipap.core.event.RespiratoryEventType

/** 事件列表查询入参(类型过滤可省,limit 为 SQL 端截断条数) */
data class EventListParam(
    val sessionId: Long,
    /** 类型过滤;null 不过滤 */
    val type: RespiratoryEventType?,
    val limit: Int,
    /** 起始偏移(续页) */
    val offset: Int = 0,
)
