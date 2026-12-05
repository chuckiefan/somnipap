package com.chuckiefan.somnipap.mcp.biz.action

import com.chuckiefan.somnipap.core.query.DeviceOverview
import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.mcp.biz.factory.McpResponseFactory
import io.modelcontextprotocol.spec.McpSchema

/** get_device_info:设备概况(序列号脱敏,环境与数据现状确认) */
class DeviceInfoToolAction(private val query: SessionQuery) : ToolAction {
    override fun call(args: Map<String, Any?>): McpSchema.CallToolResult {
        val overview = query.deviceOverview() ?: return noData()
        return McpResponseFactory.ok(payload(overview))
    }

    /* 库中无数据 */
    private fun noData(): McpSchema.CallToolResult = McpResponseFactory.notFound("库中暂无设备数据", "先运行 somnipap import 从 SD 卡导入")

    /* 响应载荷(序列号中间段打码) */
    private fun payload(overview: DeviceOverview): Map<String, Any?> = mapOf(
        "brand" to overview.brand,
        "serial_masked" to mask(overview.serialNumber),
        "model" to overview.model,
        "firmware" to overview.firmware,
        "coverage" to
            mapOf(
                "first_session_date" to overview.firstSessionDate,
                "last_session_date" to overview.lastSessionDate,
                "session_count" to overview.sessionCount,
            ),
        "last_import_at" to overview.lastImportAt,
    )

    /* 序列号脱敏:保留首尾各 2 位,中间打码 */
    private fun mask(serial: String): String {
        if (serial.length <= MASK_KEEP * 2) {
            return "*".repeat(serial.length)
        }
        return serial.take(MASK_KEEP) + "*".repeat(serial.length - MASK_KEEP * 2) + serial.takeLast(MASK_KEEP)
    }

    private companion object {
        const val MASK_KEEP = 2
    }
}
