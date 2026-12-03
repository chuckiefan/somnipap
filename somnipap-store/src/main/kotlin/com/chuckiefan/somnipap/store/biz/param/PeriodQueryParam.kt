package com.chuckiefan.somnipap.store.biz.param

import com.chuckiefan.somnipap.core.summary.SummaryMetric
import java.time.LocalDate

/** 跨夜统计查询参数(区间闭区间) */
data class PeriodQueryParam(
    val from: LocalDate,
    val to: LocalDate,
    /** 参与统计的指标集合 */
    val metrics: Collection<SummaryMetric>,
)
