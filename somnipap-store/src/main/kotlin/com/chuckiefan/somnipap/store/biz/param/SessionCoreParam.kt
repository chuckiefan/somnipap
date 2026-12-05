package com.chuckiefan.somnipap.store.biz.param

import java.time.LocalDate
import java.time.LocalDateTime

/** session 表核心列的更新载荷(source_hash 变化重导入时整体刷新) */
data class SessionCoreParam(
    val deviceId: Long,
    val sessionDate: LocalDate,
    val startAt: LocalDateTime?,
    val endAt: LocalDateTime?,
    val durationMinutes: Double?,
    val utcOffset: String?,
    val sourceHash: String,
    val importedAt: LocalDateTime,
)
