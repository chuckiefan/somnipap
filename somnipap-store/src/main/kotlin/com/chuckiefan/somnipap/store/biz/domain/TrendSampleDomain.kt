package com.chuckiefan.somnipap.store.biz.domain

/** trend_sample 表行:一个采样时刻的全部通道值;卡上无对应通道时为 null */
data class TrendSampleDomain(
    val fileId: Long,
    /** 相对该夜开始时刻的秒数 */
    val offsetSeconds: Long,
    val leak: Double?,
    val tidalVolume: Double?,
    val minuteVentilation: Double?,
    val respiratoryRate: Double?,
    val ipap: Double?,
    val epap: Double?,
    val therapyPressure: Double?,
    val snoreIndex: Double?,
    val flowLimitation: Double?,
    val maskPressure: Double?,
)
