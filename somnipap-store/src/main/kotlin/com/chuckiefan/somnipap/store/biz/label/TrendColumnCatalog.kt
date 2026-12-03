package com.chuckiefan.somnipap.store.biz.label

import com.chuckiefan.somnipap.core.trend.TrendChannel

/**
 * 标准趋势通道到数据库列名的映射目录(支撑数据,与 V1 基线 DDL 对应)。
 * FLOW/SPO2/PULSE 属波形与血氧通道,原始文件归档不进趋势表,不在映射内。
 */
object TrendColumnCatalog {
    /** 2 秒趋势真相表的趋势值列名 */
    val sampleColumns: Map<TrendChannel, String> =
        mapOf(
            TrendChannel.LEAK to "leak_l_min",
            TrendChannel.TIDAL_VOLUME to "tidal_ml",
            TrendChannel.MINUTE_VENTILATION to "minute_vent_l",
            TrendChannel.RESPIRATORY_RATE to "resp_rate",
            TrendChannel.IPAP to "ipap_cmh2o",
            TrendChannel.EPAP to "epap_cmh2o",
            TrendChannel.THERAPY_PRESSURE to "pressure_cmh2o",
            TrendChannel.SNORE_INDEX to "snore_index",
            TrendChannel.FLOW_LIMITATION to "flow_limit_pct",
            TrendChannel.MASK_PRESSURE to "mask_pressure_cmh2o",
        )

    /** 分钟预聚合表的列名前缀(拼接 _min/_mean/_max 后缀) */
    val minutePrefixes: Map<TrendChannel, String> =
        mapOf(
            TrendChannel.LEAK to "leak",
            TrendChannel.TIDAL_VOLUME to "tidal",
            TrendChannel.MINUTE_VENTILATION to "minute_vent",
            TrendChannel.RESPIRATORY_RATE to "resp_rate",
            TrendChannel.IPAP to "ipap",
            TrendChannel.EPAP to "epap",
            TrendChannel.THERAPY_PRESSURE to "pressure",
            TrendChannel.SNORE_INDEX to "snore",
            TrendChannel.FLOW_LIMITATION to "flow_limit",
            TrendChannel.MASK_PRESSURE to "mask_pressure",
        )
}
