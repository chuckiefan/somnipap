package com.chuckiefan.somnipap.mcp.biz.action

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.query.EventPage
import com.chuckiefan.somnipap.core.query.EventQuery
import com.chuckiefan.somnipap.core.query.EventRecord
import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.mcp.biz.catalog.McpLimits
import com.chuckiefan.somnipap.mcp.biz.factory.McpArgsFactory
import com.chuckiefan.somnipap.mcp.biz.factory.McpResponseFactory
import io.modelcontextprotocol.spec.McpSchema
import java.time.LocalDate

/** list_respiratory_events:呼吸事件清单(超限截断,以 offset 续页) */
class RespiratoryEventsToolAction(private val query: SessionQuery) : ToolAction {
    override fun call(args: Map<String, Any?>): McpSchema.CallToolResult {
        val date = McpArgsFactory.date(args, "date")
        val type = McpArgsFactory.eventType(args)
        val limit = McpArgsFactory.int(args, "limit", McpArgsFactory.IntBounds(McpLimits.EVENTS_DEFAULT_LIMIT, McpLimits.EVENTS_MAX_LIMIT))
        val offset = McpArgsFactory.offset(args, "offset")
        val page = query.events(EventQuery(date, type, limit, offset))
        if (page.total == 0 && query.sessionDetail(date) == null) {
            return notFound(date)
        }
        return McpResponseFactory.ok(payload(date, type, page))
    }

    /* 查无该夜 */
    private fun notFound(date: LocalDate): McpSchema.CallToolResult =
        McpResponseFactory.notFound("没有 $date 的治疗夜数据", "先用 list_sessions 查看数据覆盖范围")

    /* 响应载荷 */
    private fun payload(date: LocalDate, type: RespiratoryEventType?, page: EventPage): Map<String, Any?> = mapOf(
        "date" to date.toString(),
        "type" to type?.name,
        "total" to page.total,
        "truncated" to page.truncated,
        "next_offset" to page.nextOffset,
        "events" to page.events.map { eventOf(it) },
        "units" to mapOf("duration_seconds" to "s"),
    )

    /* 单事件 */
    private fun eventOf(event: EventRecord): Map<String, Any?> = mapOf(
        "occurred_at" to event.occurredAt.toString(),
        "type" to event.type.name,
        "duration_seconds" to event.durationSeconds,
    )
}
