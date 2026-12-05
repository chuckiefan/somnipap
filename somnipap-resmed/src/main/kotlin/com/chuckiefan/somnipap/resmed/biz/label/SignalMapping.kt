package com.chuckiefan.somnipap.resmed.biz.label

import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.trend.TrendChannel

/** 信号标签的归宿 */
sealed interface SignalMapping {
    /** 映射到趋势通道;scale 把 EDF 层给出的物理值换算成模型单位 */
    data class Trend(val channel: TrendChannel, val scale: Double) : SignalMapping

    /** 映射到汇总指标;scale 同上 */
    data class Summary(val metric: SummaryMetric, val scale: Double) : SignalMapping

    /** 映射到治疗设置项 */
    data class Setting(val key: SettingKey) : SignalMapping

    /** 认识但暂不入库 */
    object Recognized : SignalMapping
}
