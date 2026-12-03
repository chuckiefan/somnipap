package com.chuckiefan.somnipap.core.query

import com.chuckiefan.somnipap.core.trend.TrendChannel
import java.time.LocalDate

/** 一个通道的聚合趋势序列 */
data class TrendPointSeries(
    val channel: TrendChannel,
    /** 聚合区间内的点数;样本不足以铺满该夜时尾部留空 */
    val pointCount: Int,
    /** 各区间点值(区间内样本均值);该区间无样本时为 null(断点) */
    val points: List<Double?>,
)

/** 聚合后的趋势序列集合:查询走分钟预聚合表,区间按 [intervalMinutes] 归并 */
data class TrendSeriesSet(
    /** 治疗日(正午切分) */
    val sessionDate: LocalDate,
    /** 聚合区间(分钟) */
    val intervalMinutes: Int,
    val series: List<TrendPointSeries>,
)
