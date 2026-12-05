package com.chuckiefan.somnipap.core.event

import java.time.LocalDateTime

/** 呼吸事件的类型(EVE 呼吸事件与 CSL 陈-施周期) */
enum class RespiratoryEventType {
    /** 阻塞型呼吸暂停 */
    OBSTRUCTIVE_APNEA,

    /** 中枢型呼吸暂停 */
    CENTRAL_APNEA,

    /** 低通气 */
    HYPOPNEA,

    /** 陈-施呼吸周期 */
    CHEYNE_STOKES,

    /** 未分类呼吸暂停(设备标注文本 Apnea) */
    UNCLASSIFIED_APNEA,
}

/** 一次呼吸事件;时刻为绝对时刻(文件开始时刻加标注相对起点) */
data class RespiratoryEvent(
    val type: RespiratoryEventType,
    val occurredAt: LocalDateTime,
    /** 事件时长(秒);标注未给出时长时为 null */
    val durationSeconds: Double?,
    /** 来源标注文件的卡上相对路径 */
    val sourcePath: String = "",
)
