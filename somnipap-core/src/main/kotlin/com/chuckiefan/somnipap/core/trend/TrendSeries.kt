package com.chuckiefan.somnipap.core.trend

import java.time.LocalDateTime

/**
 * 一个趋势通道样本序列的描述(不携带样本),起于 [startedAt],按固定间隔采样;
 * 样本经 [com.chuckiefan.somnipap.core.spi.DeviceAdapter.readSamples] 按来源文件按需读取。
 */
data class TrendSeries(
    val channel: TrendChannel,
    val startedAt: LocalDateTime,
    /** 采样间隔(秒):PLD 2 秒、BRP 0.04 秒、SAD 1 秒 */
    val sampleIntervalSeconds: Double,
    /** 样本总数:每记录采样数 × 记录数 */
    val sampleCount: Long,
    /** 来源数据文件的卡上相对路径 */
    val sourcePath: String,
)
