package com.chuckiefan.somnipap.mcp.biz.action

import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.core.query.TherapySettingsAt
import com.chuckiefan.somnipap.core.summary.TherapySettings
import com.chuckiefan.somnipap.mcp.biz.factory.McpArgsFactory
import com.chuckiefan.somnipap.mcp.biz.factory.McpResponseFactory
import io.modelcontextprotocol.spec.McpSchema
import java.time.LocalDate

/** get_therapy_settings:治疗设置(处方核对;省略日期取最新夜) */
class TherapySettingsToolAction(private val query: SessionQuery) : ToolAction {
    override fun call(args: Map<String, Any?>): McpSchema.CallToolResult {
        val date = McpArgsFactory.optionalDate(args, "date")
        val at = query.therapySettings(date) ?: return notFound(date)
        return McpResponseFactory.ok(payload(at))
    }

    /* 查不到设置 */
    private fun notFound(date: LocalDate?): McpSchema.CallToolResult = McpResponseFactory.notFound(
        "没有治疗设置数据${date?.let { "($it)" } ?: ""}",
        "STR 记录未携带设置或库中暂无数据;先用 list_sessions 确认覆盖范围",
    )

    /* 响应载荷 */
    private fun payload(at: TherapySettingsAt): Map<String, Any?> = mapOf(
        "date" to at.sessionDate.toString(),
        "settings" to settingsOf(at.settings),
        "units" to
            mapOf(
                "settings.min_pressure" to "cmH2O",
                "settings.max_pressure" to "cmH2O",
            ),
    )

    /* 设置块 */
    private fun settingsOf(settings: TherapySettings): Map<String, Any?> = mapOf(
        "mode" to settings.mode,
        "min_pressure" to settings.minPressure,
        "max_pressure" to settings.maxPressure,
        "epr_type" to settings.eprType,
        "epr_level" to settings.eprLevel,
    )
}
