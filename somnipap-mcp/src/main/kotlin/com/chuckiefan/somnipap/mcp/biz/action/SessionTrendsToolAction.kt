package com.chuckiefan.somnipap.mcp.biz.action

import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.core.query.TrendPointSeries
import com.chuckiefan.somnipap.core.query.TrendSeriesSet
import com.chuckiefan.somnipap.mcp.biz.catalog.McpLimits
import com.chuckiefan.somnipap.mcp.biz.factory.McpArgsFactory
import com.chuckiefan.somnipap.mcp.biz.factory.McpResponseFactory
import io.modelcontextprotocol.spec.McpSchema
import java.time.LocalDate

/** get_session_trends:聚合趋势序列(默认 5 分钟粒度) */
class SessionTrendsToolAction(private val query: SessionQuery) : ToolAction {
    override fun call(args: Map<String, Any?>): McpSchema.CallToolResult {
        val date = McpArgsFactory.date(args, "date")
        val channels = McpArgsFactory.channels(args)
        val interval = McpArgsFactory.int(
            args,
            "interval_min",
            McpArgsFactory.IntBounds(McpLimits.TREND_DEFAULT_INTERVAL_MIN, Int.MAX_VALUE),
        )
        val set = query.trendSeries(date, channels, interval) ?: return notFound(date)
        return McpResponseFactory.ok(payload(set))
    }

    /* 查无该夜 */
    private fun notFound(date: LocalDate): McpSchema.CallToolResult =
        McpResponseFactory.notFound("没有 $date 的治疗夜数据", "先用 list_sessions 查看数据覆盖范围")

    /* 响应载荷:start_at 是时间锚点(第 i 个点覆盖 [start_at + i × 区间, start_at + (i + 1) × 区间)),点数超上限时截断并标记 */
    private fun payload(set: TrendSeriesSet): Map<String, Any?> {
        val truncated = set.series.any { it.points.size > McpLimits.TREND_MAX_POINTS }
        return mapOf(
            "date" to set.sessionDate.toString(),
            "interval_minutes" to set.intervalMinutes,
            "start_at" to set.startAt,
            "truncated" to truncated,
            "series" to set.series.map { seriesOf(it) },
        )
    }

    /* 单通道序列(点值超上限截断) */
    private fun seriesOf(series: TrendPointSeries): Map<String, Any?> = mapOf(
        "channel" to series.channel.name,
        "unit" to (series.channel.unit ?: ""),
        "count" to series.points.size.coerceAtMost(McpLimits.TREND_MAX_POINTS),
        "points" to series.points.take(McpLimits.TREND_MAX_POINTS),
    )
}
