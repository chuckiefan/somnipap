package com.chuckiefan.somnipap.mcp.biz.action

import com.chuckiefan.somnipap.core.query.SessionDetail
import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.mcp.biz.factory.McpArgsFactory
import com.chuckiefan.somnipap.mcp.biz.factory.McpResponseFactory
import io.modelcontextprotocol.spec.McpSchema
import java.time.LocalDate

/** get_session_summary:单夜总览(全部汇总指标 + 当日治疗设置) */
class SessionSummaryToolAction(private val query: SessionQuery) : ToolAction {
    override fun call(args: Map<String, Any?>): McpSchema.CallToolResult {
        val date = McpArgsFactory.date(args, "date")
        val detail = query.sessionDetail(date) ?: return notFound(date)
        return McpResponseFactory.ok(payload(detail))
    }

    /* 查无该夜 */
    private fun notFound(date: LocalDate): McpSchema.CallToolResult =
        McpResponseFactory.notFound("没有 $date 的治疗夜数据", "先用 list_sessions 查看数据覆盖范围")

    /* 响应载荷 */
    private fun payload(detail: SessionDetail): Map<String, Any?> = mapOf(
        "date" to detail.sessionDate.toString(),
        "utc_offset" to detail.utcOffset,
        "start_at" to detail.startAt,
        "end_at" to detail.endAt,
        "duration_minutes" to detail.durationMinutes,
        "summary" to summaryOf(detail),
        "settings" to settingsOf(detail),
        "file_count" to detail.fileCount,
        "unknown_label_count" to detail.unknownLabelCount,
        "units" to UNITS,
    )

    /* 汇总块 */
    private fun summaryOf(detail: SessionDetail): Map<String, Any?>? {
        val summary = detail.summary ?: return null
        return mapOf(
            "ahi" to summary.ahi,
            "ai" to summary.ai,
            "hi" to summary.hi,
            "leak_median" to summary.leakMedian,
            "leak_95p" to summary.leak95p,
            "leak_max" to summary.leakMax,
            "pressure_median" to summary.pressureMedian,
            "pressure_95p" to summary.pressure95p,
            "pressure_max" to summary.pressureMax,
            "tidal_volume_median" to summary.tidalVolumeMedian,
            "minute_ventilation_median" to summary.minuteVentilationMedian,
            "mask_on_minutes" to summary.maskOnMinutes,
        )
    }

    /* 设置块 */
    private fun settingsOf(detail: SessionDetail): Map<String, Any?>? {
        val settings = detail.settings ?: return null
        return mapOf(
            "mode" to settings.mode,
            "min_pressure" to settings.minPressure,
            "max_pressure" to settings.maxPressure,
            "epr_type" to settings.eprType,
            "epr_level" to settings.eprLevel,
        )
    }

    private companion object {
        val UNITS: Map<String, String> =
            mapOf(
                "duration_minutes" to "min",
                "summary.ahi" to "1/h",
                "summary.ai" to "1/h",
                "summary.hi" to "1/h",
                "summary.leak_median" to "L/min",
                "summary.leak_95p" to "L/min",
                "summary.leak_max" to "L/min",
                "summary.pressure_median" to "cmH2O",
                "summary.pressure_95p" to "cmH2O",
                "summary.pressure_max" to "cmH2O",
                "summary.tidal_volume_median" to "mL",
                "summary.minute_ventilation_median" to "L/min",
                "summary.mask_on_minutes" to "min",
                "settings.min_pressure" to "cmH2O",
                "settings.max_pressure" to "cmH2O",
            )
    }
}
