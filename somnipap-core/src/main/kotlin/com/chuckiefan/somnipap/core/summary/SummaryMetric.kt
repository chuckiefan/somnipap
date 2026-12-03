package com.chuckiefan.somnipap.core.summary

/**
 * STR 每日汇总携带的指标。字段清单来自格式事实底册第 2 节:AHI/AI/HI、
 * 漏气与压力的 50%/95% 分位与最大值、潮气量/分钟通气量统计、使用时长。
 */
enum class SummaryMetric(
    /** 指标值的物理单位 */
    val unit: String,
) {
    /** 呼吸暂停低通气指数(次/小时) */
    AHI("1/h"),

    /** 呼吸暂停指数(次/小时) */
    AI("1/h"),

    /** 低通气指数(次/小时) */
    HI("1/h"),

    /** 漏气中位数(升/分) */
    LEAK_MEDIAN("L/min"),

    /** 漏气 95 分位(升/分) */
    LEAK_95P("L/min"),

    /** 漏气最大值(升/分) */
    LEAK_MAX("L/min"),

    /** 治疗压力中位数(厘米水柱) */
    PRESSURE_MEDIAN("cmH2O"),

    /** 治疗压力 95 分位(厘米水柱) */
    PRESSURE_95P("cmH2O"),

    /** 治疗压力最大值(厘米水柱) */
    PRESSURE_MAX("cmH2O"),

    /** 潮气量中位数(毫升) */
    TIDAL_VOLUME_MEDIAN("mL"),

    /** 分钟通气量中位数(升/分) */
    MINUTE_VENTILATION_MEDIAN("L/min"),

    /** 戴面罩时长(分钟) */
    MASK_ON_MINUTES("min"),
}
