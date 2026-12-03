package com.chuckiefan.somnipap.store.biz.domain

/** therapy_setting 表行;STR 未携带对应项时为 null */
data class SettingDomain(
    val sessionId: Long,
    /** 治疗模式,如 CPAP / APAP */
    val mode: String?,
    val minPressure: Double?,
    val maxPressure: Double?,
    val eprType: String?,
    val eprLevel: Int?,
    /** 完整设置解析结果兜底 */
    val rawJson: String?,
)
