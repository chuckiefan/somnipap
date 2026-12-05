package com.chuckiefan.somnipap.store.biz.domain

/** session_summary 表行;卡上无对应统计时为 null */
data class SummaryDomain(
    val sessionId: Long,
    val ahi: Double?,
    val ai: Double?,
    val hi: Double?,
    val leakMedian: Double?,
    val leak95p: Double?,
    val leakMax: Double?,
    val pressureMedian: Double?,
    val pressure95p: Double?,
    val pressureMax: Double?,
    val tidalVolumeMedian: Double?,
    val minuteVentilationMedian: Double?,
    val maskOnMinutes: Double?,
    /** 完整解析结果兜底(全部汇总指标的 JSON) */
    val rawJson: String?,
)
