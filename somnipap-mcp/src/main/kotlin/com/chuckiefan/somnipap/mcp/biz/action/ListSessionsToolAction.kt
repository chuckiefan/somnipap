package com.chuckiefan.somnipap.mcp.biz.action

import com.chuckiefan.somnipap.core.query.SessionListItem
import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.mcp.biz.catalog.McpLimits
import com.chuckiefan.somnipap.mcp.biz.factory.McpArgsFactory
import com.chuckiefan.somnipap.mcp.biz.factory.McpResponseFactory
import io.modelcontextprotocol.spec.McpSchema

/** list_sessions:夜列表(模型的首选入口;超限时保留最近的夜) */
class ListSessionsToolAction(private val query: SessionQuery) : ToolAction {
    override fun call(args: Map<String, Any?>): McpSchema.CallToolResult {
        val from = McpArgsFactory.optionalDate(args, "from")
        val to = McpArgsFactory.optionalDate(args, "to")
        val limit =
            McpArgsFactory.int(
                args,
                "limit",
                McpArgsFactory.IntBounds(McpLimits.SESSIONS_DEFAULT_LIMIT, McpLimits.SESSIONS_MAX_LIMIT),
            )
        /* 多取一行判断是否还有更早的夜(升序输出下它排在首位),省掉第二次查询 */
        val rows = query.listSessions(from, to, limit + PROBE_ROWS)
        return McpResponseFactory.ok(payload(rows.takeLast(limit), rows.size > limit, limit))
    }

    /* 响应载荷:夜行 + 单位元数据;被截断时附续查提示 */
    private fun payload(nights: List<SessionListItem>, truncated: Boolean, limit: Int): Map<String, Any?> {
        val payload = LinkedHashMap<String, Any?>()
        payload["count"] = nights.size
        payload["truncated"] = truncated
        if (truncated) {
            payload["hint"] = "只含最近 $limit 夜;更早的夜请用 from/to 指定日期范围后查询"
        }
        payload["nights"] = nights.map { rowOf(it) }
        payload["units"] = UNITS
        return payload
    }

    /* 单夜行 */
    private fun rowOf(item: SessionListItem): Map<String, Any?> = mapOf(
        "date" to item.sessionDate.toString(),
        "duration_minutes" to item.durationMinutes,
        "ahi" to item.ahi,
        "leak_95p" to item.leak95p,
        "pressure_median" to item.pressureMedian,
    )

    private companion object {
        /* 截断探针:多取的行数 */
        const val PROBE_ROWS = 1

        val UNITS: Map<String, String> =
            mapOf(
                "duration_minutes" to "min",
                "ahi" to "1/h",
                "leak_95p" to "L/min",
                "pressure_median" to "cmH2O",
            )
    }
}
