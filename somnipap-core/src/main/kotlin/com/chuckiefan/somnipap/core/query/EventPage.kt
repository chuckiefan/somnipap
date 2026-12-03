package com.chuckiefan.somnipap.core.query

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import java.time.LocalDate
import java.time.LocalDateTime

/** 一条呼吸事件(绝对时刻) */
data class EventRecord(
    val occurredAt: LocalDateTime,
    val type: RespiratoryEventType,
    /** 事件时长(秒);标注未给出时为 null */
    val durationSeconds: Double?,
)

/** 事件列表页:超出 limit 时截断并给出事件总数与续页偏移 */
data class EventPage(
    /** 治疗日(正午切分) */
    val sessionDate: LocalDate,
    /** 该夜符合过滤条件的事件总数(不受 limit 影响) */
    val total: Int,
    /** 返回列表是否被 limit 截断 */
    val truncated: Boolean,
    val events: List<EventRecord>,
    /** 下一页起始偏移(按 offset+limit 续取);没有更多事件时为 null */
    val nextOffset: Int? = null,
)
