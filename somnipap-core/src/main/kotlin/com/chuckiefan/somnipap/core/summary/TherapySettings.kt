package com.chuckiefan.somnipap.core.summary

/** 当日治疗设置(随 STR 每日记录);卡上无对应项时为 null */
data class TherapySettings(
    /** 治疗模式,如 CPAP / APAP */
    val mode: String?,
    /** 处方压力下限(厘米水柱) */
    val minPressure: Double?,
    /** 处方压力上限(厘米水柱) */
    val maxPressure: Double?,
    /** 呼气压力释放类型 */
    val eprType: String?,
    /** 呼气压力释放级别 */
    val eprLevel: Int?,
)
