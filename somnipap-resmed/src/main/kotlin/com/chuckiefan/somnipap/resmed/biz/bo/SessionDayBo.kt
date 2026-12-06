package com.chuckiefan.somnipap.resmed.biz.bo

import com.chuckiefan.somnipap.core.event.RespiratoryEvent
import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.summary.TherapySettings
import com.chuckiefan.somnipap.core.trend.TrendSeries

/** 单个治疗日的装配累积:manager 逐文件填充后转成会话清单 */
data class SessionDayBo(
    /** 该日参与装配的数据文件(含 STR 记录对应项) */
    val files: MutableList<ScannedFileBo> = mutableListOf(),
    /** 相对路径 → 该文件的数据记录条数 */
    val recordCounts: MutableMap<String, Int> = mutableMapOf(),
    /** STR 记录给出的该日汇总指标 */
    var metrics: Map<SummaryMetric, Double> = emptyMap(),
    /** STR 记录给出的该日治疗设置 */
    var settings: TherapySettings? = null,
    /** 该日各趋势通道序列 */
    val trends: MutableList<TrendSeries> = mutableListOf(),
    /** 该日的呼吸事件与周期标注 */
    val events: MutableList<RespiratoryEvent> = mutableListOf(),
    /** 该日全部未识别标签 */
    val unknowns: MutableList<UnknownLabel> = mutableListOf(),
)
