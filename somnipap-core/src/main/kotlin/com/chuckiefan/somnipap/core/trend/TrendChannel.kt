package com.chuckiefan.somnipap.core.trend

/**
 * 标准趋势通道(设备无关)。清单来自格式事实底册:PLD 低分辨率趋势的
 * 漏气、潮气量、分钟通气量、呼吸率、压力与鼾声等通道,BRP 波形的流量,
 * SAD 的血氧与脉率;同一语义通道在不同文件类型间复用(如 PLD 与 BRP
 * 的面罩压力)。
 */
enum class TrendChannel {
    LEAK,
    TIDAL_VOLUME,
    MINUTE_VENTILATION,
    RESPIRATORY_RATE,
    IPAP,
    EPAP,
    THERAPY_PRESSURE,
    SNORE_INDEX,
    FLOW_LIMITATION,
    MASK_PRESSURE,
    FLOW,
    SPO2,
    PULSE,
}
