package com.chuckiefan.somnipap.core.query

import com.chuckiefan.somnipap.core.summary.SummaryMetric
import java.time.LocalDate

/** 单个指标的跨夜统计 */
data class MetricStatistics(
    /** 参与统计的夜数(该指标有值的夜) */
    val nights: Int,
    val mean: Double?,
    val median: Double?,
)

/** 跨夜统计:区间内逐夜序列与所选指标的统计值 */
data class PeriodStatistics(
    /** 统计区间起止(闭区间) */
    val from: LocalDate,
    val to: LocalDate,
    /** 区间内的逐夜序列,按日期升序 */
    val nights: List<SessionListItem>,
    /** 所选指标的统计值 */
    val metricStatistics: Map<SummaryMetric, MetricStatistics>,
)
