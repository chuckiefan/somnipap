package com.chuckiefan.somnipap.core.trend

import java.time.LocalDateTime

/** 一个趋势通道的样本序列(物理值),起于 [startedAt],按固定间隔采样 */
data class TrendSeries(
    val channel: TrendChannel,
    val startedAt: LocalDateTime,
    /** 采样间隔(秒):PLD 2 秒、BRP 0.04 秒、SAD 1 秒 */
    val sampleIntervalSeconds: Double,
    /** 采样值(物理单位:压力厘米水柱、漏气升/分、潮气量毫升等) */
    val samples: List<Double>,
    /** 来源数据文件的卡上相对路径 */
    val sourcePath: String = "",
)
