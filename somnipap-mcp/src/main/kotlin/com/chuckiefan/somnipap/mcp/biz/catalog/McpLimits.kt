package com.chuckiefan.somnipap.mcp.biz.catalog

import com.chuckiefan.somnipap.core.trend.TrendChannel

/** MCP 工具的响应体积硬上限与默认值(规划 7.3 节):超限返回截断标记 */
object McpLimits {
    /** 夜列表:默认与上限 */
    const val SESSIONS_DEFAULT_LIMIT = 30

    const val SESSIONS_MAX_LIMIT = 100

    /** 事件列表:默认与上限 */
    const val EVENTS_DEFAULT_LIMIT = 200

    const val EVENTS_MAX_LIMIT = 200

    /** 趋势点数上限(每夜 24 小时,1 分钟粒度即 1440 点,阈值取规划值) */
    const val TREND_MAX_POINTS = 2000

    /** 聚合趋势默认区间(分钟) */
    const val TREND_DEFAULT_INTERVAL_MIN = 5

    /** 聚合趋势默认通道:漏气 + 治疗压力 + 分钟通气量 */
    val TREND_DEFAULT_CHANNELS: List<TrendChannel> =
        listOf(TrendChannel.LEAK, TrendChannel.THERAPY_PRESSURE, TrendChannel.MINUTE_VENTILATION)

    /** 跨夜统计的夜数上限 */
    const val PERIOD_MAX_NIGHTS = 400
}
