package com.chuckiefan.somnipap.resmed.biz.label

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.trend.TrendChannel

/**
 * 设备信号标签到标准通道、事件标注文本到事件类型的映射目录。
 *
 * 标签随设备界面语言本地化,条目来源分两类:
 * 1. 格式事实底册(docs/resmed-s10-format.md)载明的通道与事件中文名;
 * 2. 底册名词表收录的通用缩写与标准医学术语(IPAP/EPAP、Obstructive Apnea 等)。
 *
 * 真实设备上的完整标签清单(尤其中文设备的信号标签)待实测后在此补充;
 * 目录未收录的标签由装配层全部归入未识别报告,不静默丢弃。
 */
object SignalLabelCatalog {
    /** 信号标签 → 候选通道序列;同名双通道按出现顺序对应候选 */
    private val trendLabels: Map<String, List<TrendChannel>> =
        mapOf(
            "漏气" to listOf(TrendChannel.LEAK),
            "潮气量" to listOf(TrendChannel.TIDAL_VOLUME),
            "分钟通气量" to listOf(TrendChannel.MINUTE_VENTILATION),
            "呼吸率" to listOf(TrendChannel.RESPIRATORY_RATE),
            "吸气压" to listOf(TrendChannel.IPAP),
            "呼气压" to listOf(TrendChannel.EPAP),
            "IPAP" to listOf(TrendChannel.IPAP),
            "EPAP" to listOf(TrendChannel.EPAP),
            "治疗压力" to listOf(TrendChannel.THERAPY_PRESSURE),
            /* 同名双通道:同一标签出现两次,按出现顺序对应治疗压力与面罩压力(顺序待实测校准) */
            "压力" to listOf(TrendChannel.THERAPY_PRESSURE, TrendChannel.MASK_PRESSURE),
            "面罩压力" to listOf(TrendChannel.MASK_PRESSURE),
            "鼾声指数" to listOf(TrendChannel.SNORE_INDEX),
            "流量受限" to listOf(TrendChannel.FLOW_LIMITATION),
            "流量" to listOf(TrendChannel.FLOW),
            "血氧饱和度" to listOf(TrendChannel.SPO2),
            "脉率" to listOf(TrendChannel.PULSE),
            /* 通用英文术语(真机实测后校准) */
            "Leak" to listOf(TrendChannel.LEAK),
            "Tidal Volume" to listOf(TrendChannel.TIDAL_VOLUME),
            "Minute Ventilation" to listOf(TrendChannel.MINUTE_VENTILATION),
            "Resp Rate" to listOf(TrendChannel.RESPIRATORY_RATE),
            "Therapy Pressure" to listOf(TrendChannel.THERAPY_PRESSURE),
            "Pressure" to listOf(TrendChannel.THERAPY_PRESSURE, TrendChannel.MASK_PRESSURE),
            "Mask Pressure" to listOf(TrendChannel.MASK_PRESSURE),
            "Snore Index" to listOf(TrendChannel.SNORE_INDEX),
            "Flow Limitation" to listOf(TrendChannel.FLOW_LIMITATION),
            "Flow" to listOf(TrendChannel.FLOW),
            "SpO2" to listOf(TrendChannel.SPO2),
            "Pulse" to listOf(TrendChannel.PULSE),
        )

    /** 事件标注文本 → 事件类型;未收录返回 null */
    private val eventTexts: Map<String, RespiratoryEventType> =
        mapOf(
            "阻塞性呼吸暂停" to RespiratoryEventType.OBSTRUCTIVE_APNEA,
            "中枢型呼吸暂停" to RespiratoryEventType.CENTRAL_APNEA,
            "低通气" to RespiratoryEventType.HYPOPNEA,
            "陈-施呼吸周期" to RespiratoryEventType.CHEYNE_STOKES,
            "Obstructive Apnea" to RespiratoryEventType.OBSTRUCTIVE_APNEA,
            "Central Apnea" to RespiratoryEventType.CENTRAL_APNEA,
            "Hypopnea" to RespiratoryEventType.HYPOPNEA,
            "Cheyne-Stokes" to RespiratoryEventType.CHEYNE_STOKES,
        )

    /** STR 汇总信号标签 → 汇总指标 */
    private val summaryLabels: Map<String, List<SummaryMetric>> =
        mapOf(
            "呼吸暂停低通气指数" to listOf(SummaryMetric.AHI),
            "呼吸暂停指数" to listOf(SummaryMetric.AI),
            "低通气指数" to listOf(SummaryMetric.HI),
            "AHI" to listOf(SummaryMetric.AHI),
            "AI" to listOf(SummaryMetric.AI),
            "HI" to listOf(SummaryMetric.HI),
            "漏气中位数" to listOf(SummaryMetric.LEAK_MEDIAN),
            "漏气95分位" to listOf(SummaryMetric.LEAK_95P),
            "漏气最大值" to listOf(SummaryMetric.LEAK_MAX),
            "压力中位数" to listOf(SummaryMetric.PRESSURE_MEDIAN),
            "压力95分位" to listOf(SummaryMetric.PRESSURE_95P),
            "压力最大值" to listOf(SummaryMetric.PRESSURE_MAX),
            "潮气量中位数" to listOf(SummaryMetric.TIDAL_VOLUME_MEDIAN),
            "分钟通气量中位数" to listOf(SummaryMetric.MINUTE_VENTILATION_MEDIAN),
            "使用时长" to listOf(SummaryMetric.MASK_ON_MINUTES),
            /* 通用英文术语(真机实测后校准) */
            "Leak Median" to listOf(SummaryMetric.LEAK_MEDIAN),
            "Leak 95th Percentile" to listOf(SummaryMetric.LEAK_95P),
            "Leak Max" to listOf(SummaryMetric.LEAK_MAX),
            "Pressure Median" to listOf(SummaryMetric.PRESSURE_MEDIAN),
            "Pressure 95th Percentile" to listOf(SummaryMetric.PRESSURE_95P),
            "Pressure Max" to listOf(SummaryMetric.PRESSURE_MAX),
            "Tidal Volume Median" to listOf(SummaryMetric.TIDAL_VOLUME_MEDIAN),
            "Minute Ventilation Median" to listOf(SummaryMetric.MINUTE_VENTILATION_MEDIAN),
            "Mask On Minutes" to listOf(SummaryMetric.MASK_ON_MINUTES),
        )

    /** 信号标签的候选通道序列;未收录返回空表 */
    fun trendChannels(label: String): List<TrendChannel> = trendLabels[label] ?: emptyList()

    /** 事件标注文本的事件类型;未收录返回 null */
    fun eventType(text: String): RespiratoryEventType? = eventTexts[text]

    /** STR 汇总信号标签的候选指标序列;未收录返回空表 */
    fun summaryMetrics(label: String): List<SummaryMetric> = summaryLabels[label] ?: emptyList()
}
