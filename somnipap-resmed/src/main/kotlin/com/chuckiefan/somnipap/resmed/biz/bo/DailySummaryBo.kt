package com.chuckiefan.somnipap.resmed.biz.bo

import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import java.time.LocalDate
import java.time.LocalDateTime

/** 单个治疗日的汇总解析结果 */
data class DailySummaryBo(
    val sessionDate: LocalDate,
    /** 该条 STR 记录的起始时刻(治疗日正午) */
    val recordStartedAt: LocalDateTime,
    /** 该日具备的汇总指标(卡上缺失的指标不出现) */
    val metrics: Map<SummaryMetric, Double>,
    /** 该日文件中未收录的信号标签 */
    val unknownLabels: List<UnknownLabel>,
)
