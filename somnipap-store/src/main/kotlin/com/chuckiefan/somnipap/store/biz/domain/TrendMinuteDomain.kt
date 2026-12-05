package com.chuckiefan.somnipap.store.biz.domain

/** 分钟聚合三元组:min/mean/max */
data class TrendTripletDomain(val min: Double?, val mean: Double?, val max: Double?)

/** trend_minute 表行:一分钟内各通道的三元组;该分钟无对应通道数据时为 null */
data class TrendMinuteDomain(
    val sessionId: Long,
    /** 相对该夜开始时刻的分钟序号 */
    val minute: Long,
    val leak: TrendTripletDomain?,
    val tidalVolume: TrendTripletDomain?,
    val minuteVentilation: TrendTripletDomain?,
    val respiratoryRate: TrendTripletDomain?,
    val ipap: TrendTripletDomain?,
    val epap: TrendTripletDomain?,
    val therapyPressure: TrendTripletDomain?,
    val snoreIndex: TrendTripletDomain?,
    val flowLimitation: TrendTripletDomain?,
    val maskPressure: TrendTripletDomain?,
)
