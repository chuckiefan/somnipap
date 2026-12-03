package com.chuckiefan.somnipap.core.trend

/**
 * 标准趋势通道(设备无关)。清单来自格式事实底册:PLD 低分辨率趋势的
 * 漏气、潮气量、分钟通气量、呼吸率、压力与鼾声等通道,BRP 波形的流量,
 * SAD 的血氧与脉率;同一语义通道在不同文件类型间复用(如 PLD 与 BRP
 * 的面罩压力)。
 */
enum class TrendChannel(
    /** 采样值的物理单位;格式底册未载明时为 null,待真实样本实测后补充 */
    val unit: String?,
) {
    /** 漏气(升/分) */
    LEAK("L/min"),

    /** 潮气量(毫升) */
    TIDAL_VOLUME("mL"),

    /** 分钟通气量(升/分) */
    MINUTE_VENTILATION("L/min"),

    /** 呼吸率(次/分) */
    RESPIRATORY_RATE("bpm"),

    /** 吸气相压力(厘米水柱) */
    IPAP("cmH2O"),

    /** 呼气相压力(厘米水柱) */
    EPAP("cmH2O"),

    /** 治疗压力(厘米水柱) */
    THERAPY_PRESSURE("cmH2O"),

    /** 鼾声指数 */
    SNORE_INDEX(null),

    /** 流量受限(占比) */
    FLOW_LIMITATION("%"),

    /** 面罩压力(厘米水柱) */
    MASK_PRESSURE("cmH2O"),

    /** 流量波形(单位待真实样本实测确认) */
    FLOW(null),

    /** 血氧饱和度(百分比) */
    SPO2("%"),

    /** 脉率(次/分) */
    PULSE("bpm"),
}
