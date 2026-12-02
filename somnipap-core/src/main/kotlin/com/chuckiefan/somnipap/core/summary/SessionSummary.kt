package com.chuckiefan.somnipap.core.summary

/** 每夜汇总(STR 每日记录解析结果);卡上无对应统计时为 null */
data class SessionSummary(
    /** 呼吸暂停低通气指数:每小时呼吸暂停与低通气次数之和 */
    val ahi: Double?,
    /** 呼吸暂停指数 */
    val ai: Double?,
    /** 低通气指数 */
    val hi: Double?,
    /** 漏气中位数(升/分) */
    val leakMedian: Double?,
    /** 漏气 95 分位(升/分) */
    val leak95p: Double?,
    /** 漏气最大值(升/分) */
    val leakMax: Double?,
    /** 治疗压力中位数(厘米水柱) */
    val pressureMedian: Double?,
    /** 治疗压力 95 分位(厘米水柱) */
    val pressure95p: Double?,
    /** 治疗压力最大值(厘米水柱) */
    val pressureMax: Double?,
    /** 潮气量中位数(毫升) */
    val tidalVolumeMedian: Double?,
    /** 分钟通气量中位数(升/分) */
    val minuteVentilationMedian: Double?,
    /** 戴面罩时长(分钟) */
    val maskOnMinutes: Double?,
)
