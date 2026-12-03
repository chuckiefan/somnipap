package com.chuckiefan.somnipap.mcp.biz.action

import com.chuckiefan.somnipap.core.query.PeriodStatistics
import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.mcp.biz.factory.McpArgsFactory
import com.chuckiefan.somnipap.mcp.biz.factory.McpResponseFactory
import io.modelcontextprotocol.spec.McpSchema

/** get_period_statistics:跨夜统计(逐夜序列 + 所选指标统计) */
class PeriodStatisticsToolAction(private val query: SessionQuery) : ToolAction {
    override fun call(args: Map<String, Any?>): McpSchema.CallToolResult {
        val from = McpArgsFactory.date(args, "from")
        val to = McpArgsFactory.date(args, "to")
        val metrics = McpArgsFactory.metrics(args)
        val stats = query.periodStatistics(from, to, metrics)
        return McpResponseFactory.ok(payload(stats))
    }

    /* 响应载荷 */
    private fun payload(stats: PeriodStatistics): Map<String, Any?> = mapOf(
        "from" to stats.from.toString(),
        "to" to stats.to.toString(),
        "nights" to stats.nights.map { rowOf(it) },
        "metric_statistics" to stats.metricStatistics.mapValues { (metric, value) -> statsOf(metric.name, value) },
        "units" to
            mapOf(
                "duration_minutes" to "min",
                "ahi" to "1/h",
                "leak_95p" to "L/min",
                "pressure_median" to "cmH2O",
            ),
    )

    /* 逐夜行 */
    private fun rowOf(item: com.chuckiefan.somnipap.core.query.SessionListItem): Map<String, Any?> = mapOf(
        "date" to item.sessionDate.toString(),
        "duration_minutes" to item.durationMinutes,
        "ahi" to item.ahi,
        "leak_95p" to item.leak95p,
        "pressure_median" to item.pressureMedian,
    )

    /* 指标统计块 */
    private fun statsOf(metricName: String, value: com.chuckiefan.somnipap.core.query.MetricStatistics): Map<String, Any?> = mapOf(
        "nights" to value.nights,
        "mean" to value.mean,
        "median" to value.median,
        "unit" to unitOf(metricName),
    )

    /* 指标单位(缺省空串由模型按名字理解) */
    private fun unitOf(metricName: String): String = com.chuckiefan.somnipap.core.summary.SummaryMetric.entries
        .firstOrNull { it.name == metricName }?.unit ?: ""
}
