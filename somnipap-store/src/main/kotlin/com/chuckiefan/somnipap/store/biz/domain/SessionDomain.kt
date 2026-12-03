package com.chuckiefan.somnipap.store.biz.domain

import java.time.LocalDate
import java.time.LocalDateTime

/** session 表行(正午切分的治疗夜);id 为 null 表示待插入的新行 */
data class SessionDomain(
    val id: Long?,
    val deviceId: Long,
    val sessionDate: LocalDate,
    /** 数据开始时刻;该夜无数据文件时为 null */
    val startAt: LocalDateTime?,
    /** 数据结束时刻 */
    val endAt: LocalDateTime?,
    /** 使用时长(分钟,戴面罩) */
    val durationMinutes: Double?,
    /** 数据时刻的 UTC 偏移 */
    val utcOffset: String?,
    /** 源内容指纹:该夜 DATALOG 文件哈希与 STR 记录摘要的联合哈希 */
    val sourceHash: String,
    val importedAt: LocalDateTime,
)
