package com.chuckiefan.somnipap.mcp.biz.catalog

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.trend.TrendChannel

/** 七个查询工具的目录:名称、描述与输入 schema(与实现一一对应,规划 7.1 节) */
object ToolCatalog {
    /** 工具描述 */
    const val LIST_SESSIONS = "list_sessions"

    const val GET_SESSION_SUMMARY = "get_session_summary"

    const val GET_SESSION_TRENDS = "get_session_trends"

    const val LIST_RESPIRATORY_EVENTS = "list_respiratory_events"

    const val GET_PERIOD_STATISTICS = "get_period_statistics"

    const val GET_THERAPY_SETTINGS = "get_therapy_settings"

    const val GET_DEVICE_INFO = "get_device_info"

    /* 通用 schema 片段 */
    private val DATE_PROPERTY: Map<String, Any> = mapOf("type" to "string", "description" to "治疗日 yyyy-MM-dd(正午切分)")

    private fun stringProperty(description: String): Map<String, Any> = mapOf("type" to "string", "description" to description)

    private fun intProperty(description: String, minimum: Int, maximum: Int? = null): Map<String, Any> {
        val schema = LinkedHashMap<String, Any>()
        schema["type"] = "integer"
        schema["description"] = description
        schema["minimum"] = minimum
        maximum?.let { schema["maximum"] = it }
        return schema
    }

    /* 枚举字符串属性 */
    private fun enumProperty(description: String, values: List<String>): Map<String, Any> =
        mapOf("type" to "string", "description" to "$description(须与枚举名完全一致,区分大小写)", "enum" to values)

    /* 各工具输入 schema(type: object) */
    val inputSchemas: Map<String, Map<String, Any>> =
        mapOf(
            LIST_SESSIONS to objectSchema(
                "from" to stringProperty("起始治疗日 yyyy-MM-dd(含,可省)"),
                "to" to stringProperty("结束治疗日 yyyy-MM-dd(含,可省)"),
                "limit" to
                    intProperty(
                        "返回的夜数上限,超限时保留最近的夜;默认 ${McpLimits.SESSIONS_DEFAULT_LIMIT}",
                        1,
                        McpLimits.SESSIONS_MAX_LIMIT,
                    ),
            ),
            GET_SESSION_SUMMARY to
                objectSchema(
                    "date" to DATE_PROPERTY,
                    required = listOf("date"),
                ),
            GET_SESSION_TRENDS to objectSchema(
                "date" to DATE_PROPERTY,
                "channels" to mapOf(
                    "type" to "array",
                    "items" to enumProperty("通道枚举名", TrendChannel.entries.map { it.name }),
                    "description" to "通道清单(可省,默认漏气+治疗压力+分钟通气量)",
                ),
                "interval_min" to intProperty("聚合区间(分钟),默认 ${McpLimits.TREND_DEFAULT_INTERVAL_MIN}", 1),
                required = listOf("date"),
            ),
            LIST_RESPIRATORY_EVENTS to
                objectSchema(
                    "date" to DATE_PROPERTY,
                    "type" to enumProperty("事件类型过滤(可省)", RespiratoryEventType.entries.map { it.name }),
                    "limit" to
                        intProperty(
                            "返回条数上限,默认 ${McpLimits.EVENTS_DEFAULT_LIMIT}",
                            1,
                            McpLimits.EVENTS_MAX_LIMIT,
                        ),
                    "offset" to intProperty("续页起始偏移(上一页 next_offset)", 0),
                    required = listOf("date"),
                ),
            GET_PERIOD_STATISTICS to
                objectSchema(
                    "from" to stringProperty("起始治疗日 yyyy-MM-dd(含)"),
                    "to" to stringProperty("结束治疗日 yyyy-MM-dd(含,区间上限 ${McpLimits.PERIOD_MAX_NIGHTS} 夜)"),
                    "metrics" to mapOf(
                        "type" to "array",
                        "items" to enumProperty("指标枚举名", SummaryMetric.entries.map { it.name }),
                        "description" to "参与统计的指标(可省,默认 AHI)",
                    ),
                    required = listOf("from", "to"),
                ),
            GET_THERAPY_SETTINGS to objectSchema(
                "date" to stringProperty("治疗日 yyyy-MM-dd(可省,缺省取最新夜)"),
            ),
            GET_DEVICE_INFO to objectSchema(),
        )

    /* schema 组装(required 为必填参数名,写入 schema 供客户端校验) */
    private fun objectSchema(vararg properties: Pair<String, Map<String, Any>>, required: List<String> = emptyList()): Map<String, Any> {
        val schema = LinkedHashMap<String, Any>()
        schema["type"] = "object"
        schema["properties"] = properties.toMap()
        if (required.isNotEmpty()) {
            schema["required"] = required
        }
        return schema
    }
}
