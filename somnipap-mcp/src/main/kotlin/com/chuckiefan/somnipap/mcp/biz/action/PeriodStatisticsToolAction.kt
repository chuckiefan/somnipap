package com.chuckiefan.somnipap.mcp.biz.action

import com.chuckiefan.somnipap.core.query.MetricStatistics
import com.chuckiefan.somnipap.core.query.PeriodStatistics
import com.chuckiefan.somnipap.core.query.SessionListItem
import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.mcp.biz.catalog.McpLimits
import com.chuckiefan.somnipap.mcp.biz.exceptions.McpArgumentException
import com.chuckiefan.somnipap.mcp.biz.factory.McpArgsFactory
import com.chuckiefan.somnipap.mcp.biz.factory.McpResponseFactory
import io.modelcontextprotocol.spec.McpSchema
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** get_period_statistics:跨夜统计(逐夜序列 + 所选指标统计) */
class PeriodStatisticsToolAction(private val query: SessionQuery) : ToolAction {
    override fun call(args: Map<String, Any?>): McpSchema.CallToolResult {
        val from = McpArgsFactory.date(args, "from")
        val to = McpArgsFactory.date(args, "to")
        validateRange(from, to)
        val metrics = McpArgsFactory.metrics(args)
        val stats = query.periodStatistics(from, to, metrics)
        return McpResponseFactory.ok(payload(stats))
    }

    /* 区间校验:起止顺序与夜数上限(规划 7.3 节) */
    private fun validateRange(from: LocalDate, to: LocalDate) {
        if (to.isBefore(from)) {
            throw McpArgumentException("结束日早于起始日:$from ~ $to", "from 应早于或等于 to")
        }
        val nights = ChronoUnit.DAYS.between(from, to) + 1
        if (nights > McpLimits.PERIOD_MAX_NIGHTS) {
            throw McpArgumentException("统计区间过大:共 $nights 夜", "把区间缩短到 ${McpLimits.PERIOD_MAX_NIGHTS} 夜以内")
        }
    }

    /* 响应载荷 */
    private fun payload(stats: PeriodStatistics): Map<String, Any?> = mapOf(
        "from" to stats.from.toString(),
        "to" to stats.to.toString(),
        "nights" to stats.nights.map { rowOf(it) },
        "metric_statistics" to stats.metricStatistics.mapValues { (metric, value) -> statsOf(metric, value) },
        "units" to UNITS,
    )

    /* 逐夜行 */
    private fun rowOf(item: SessionListItem): Map<String, Any?> = mapOf(
        "date" to item.sessionDate.toString(),
        "duration_minutes" to item.durationMinutes,
        "ahi" to item.ahi,
        "leak_95p" to item.leak95p,
        "pressure_median" to item.pressureMedian,
    )

    /* 指标统计块 */
    private fun statsOf(metric: SummaryMetric, value: MetricStatistics): Map<String, Any?> = mapOf(
        "nights" to value.nights,
        "mean" to value.mean,
        "median" to value.median,
        "unit" to (metric.unit ?: ""),
    )

    private companion object {
        val UNITS: Map<String, String> =
            mapOf(
                "duration_minutes" to "min",
                "ahi" to "1/h",
                "leak_95p" to "L/min",
                "pressure_median" to "cmH2O",
            )
    }
}
