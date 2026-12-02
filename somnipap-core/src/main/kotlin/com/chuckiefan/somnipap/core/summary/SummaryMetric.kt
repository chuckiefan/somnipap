package com.chuckiefan.somnipap.core.summary

/**
 * STR 每日汇总携带的指标。字段清单来自格式事实底册第 2 节:AHI/AI/HI、
 * 漏气与压力的 50%/95% 分位与最大值、潮气量/分钟通气量统计、使用时长。
 */
enum class SummaryMetric {
    AHI,
    AI,
    HI,
    LEAK_MEDIAN,
    LEAK_95P,
    LEAK_MAX,
    PRESSURE_MEDIAN,
    PRESSURE_95P,
    PRESSURE_MAX,
    TIDAL_VOLUME_MEDIAN,
    MINUTE_VENTILATION_MEDIAN,
    MASK_ON_MINUTES,
}
