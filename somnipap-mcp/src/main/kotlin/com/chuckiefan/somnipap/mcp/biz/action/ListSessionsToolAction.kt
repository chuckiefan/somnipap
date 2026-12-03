package com.chuckiefan.somnipap.mcp.biz.action

import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.mcp.biz.catalog.McpLimits
import com.chuckiefan.somnipap.mcp.biz.factory.McpArgsFactory
import com.chuckiefan.somnipap.mcp.biz.factory.McpResponseFactory
import io.modelcontextprotocol.spec.McpSchema
import java.time.LocalDate

/** list_sessions:夜列表(模型的首选入口) */
class ListSessionsToolAction(private val query: SessionQuery) : ToolAction {
    override fun call(args: Map<String, Any?>): McpSchema.CallToolResult {
        val from = McpArgsFactory.optionalDate(args, "from")
        val to = McpArgsFactory.optionalDate(args, "to")
        val limit = McpArgsFactory.int(
            args,
            "limit",
            McpArgsFactory.IntBounds(McpLimits.SESSIONS_DEFAULT_LIMIT, McpLimits.SESSIONS_MAX_LIMIT),
        )
        val nights = query.listSessions(from, to, limit)
        val hasMore = hasMoreRows(from, to, limit)
        return McpResponseFactory.ok(payload(nights, hasMore))
    }

    /* 截断判定:多取一行看是否还有 */
    private fun hasMoreRows(from: LocalDate?, to: LocalDate?, limit: Int): Boolean = query.listSessions(from, to, limit + 1).size > limit

    /* 响应载荷:夜行 + 单位元数据 */
    private fun payload(nights: List<com.chuckiefan.somnipap.core.query.SessionListItem>, truncated: Boolean): Map<String, Any?> = mapOf(
        "count" to nights.size,
        "truncated" to truncated,
        "nights" to nights.map { rowOf(it) },
        "units" to
            mapOf(
                "duration_minutes" to "min",
                "ahi" to "1/h",
                "leak_95p" to "L/min",
                "pressure_median" to "cmH2O",
            ),
    )

    /* 单夜行 */
    private fun rowOf(item: com.chuckiefan.somnipap.core.query.SessionListItem): Map<String, Any?> = mapOf(
        "date" to item.sessionDate.toString(),
        "duration_minutes" to item.durationMinutes,
        "ahi" to item.ahi,
        "leak_95p" to item.leak95p,
        "pressure_median" to item.pressureMedian,
    )
}
