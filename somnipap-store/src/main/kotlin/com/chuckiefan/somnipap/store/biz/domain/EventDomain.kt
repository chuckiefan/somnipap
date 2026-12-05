package com.chuckiefan.somnipap.store.biz.domain

import com.chuckiefan.somnipap.core.event.RespiratoryEventType

/** respiratory_event 表行 */
data class EventDomain(
    val sessionId: Long,
    val fileId: Long,
    /** 相对该夜开始时刻的秒数 */
    val offsetSeconds: Long,
    /** 事件时长(秒);标注未给出时为 null */
    val durationSeconds: Double?,
    val type: RespiratoryEventType,
    /** 完整解析结果兜底 */
    val rawJson: String?,
)
