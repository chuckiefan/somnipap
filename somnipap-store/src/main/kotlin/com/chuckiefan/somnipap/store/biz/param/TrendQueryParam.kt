package com.chuckiefan.somnipap.store.biz.param

import com.chuckiefan.somnipap.core.trend.TrendChannel
import java.time.LocalDate

/** 聚合趋势查询参数 */
data class TrendQueryParam(
    val sessionDate: LocalDate,
    val channels: Collection<TrendChannel>,
    /** 聚合区间(分钟),须为正 */
    val intervalMinutes: Int,
)
