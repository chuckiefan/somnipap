package com.chuckiefan.somnipap.mcp.biz.catalog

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

    private fun intProperty(description: String, minimum: Int): Map<String, Any> =
        mapOf("type" to "integer", "description" to description, "minimum" to minimum)

    /* 各工具输入 schema(type: object) */
    val inputSchemas: Map<String, Map<String, Any>> =
        mapOf(
            LIST_SESSIONS to objectSchema(
                "from" to stringProperty("起始治疗日 yyyy-MM-dd(含,可省)"),
                "to" to stringProperty("结束治疗日 yyyy-MM-dd(含,可省)"),
                "limit" to intProperty("返回夜数上限,默认 ${McpLimits.SESSIONS_DEFAULT_LIMIT},最大 ${McpLimits.SESSIONS_MAX_LIMIT}", 1),
            ),
            GET_SESSION_SUMMARY to objectSchema("date" to DATE_PROPERTY),
            GET_SESSION_TRENDS to objectSchema(
                "date" to DATE_PROPERTY,
                "channels" to mapOf(
                    "type" to "array",
                    "items" to stringProperty("通道枚举名"),
                    "description" to "通道清单(可省,默认漏气+治疗压力+分钟通气量)",
                ),
                "interval_min" to intProperty("聚合区间(分钟),默认 ${McpLimits.TREND_DEFAULT_INTERVAL_MIN}", 1),
            ),
            LIST_RESPIRATORY_EVENTS to objectSchema(
                "date" to DATE_PROPERTY,
                "type" to stringProperty("事件类型过滤(可省):OBSTRUCTIVE_APNEA / CENTRAL_APNEA / HYPOPNEA / CHEYNE_STOKES"),
                "limit" to intProperty("返回条数上限,默认 ${McpLimits.EVENTS_DEFAULT_LIMIT},最大 ${McpLimits.EVENTS_MAX_LIMIT}", 1),
            ),
            GET_PERIOD_STATISTICS to objectSchema(
                "from" to stringProperty("起始治疗日 yyyy-MM-dd(含)"),
                "to" to stringProperty("结束治疗日 yyyy-MM-dd(含)"),
                "metrics" to mapOf(
                    "type" to "array",
                    "items" to stringProperty("指标枚举名"),
                    "description" to "参与统计的指标(可省,默认 AHI)",
                ),
            ),
            GET_THERAPY_SETTINGS to objectSchema(
                "date" to stringProperty("治疗日 yyyy-MM-dd(可省,缺省取最新夜)"),
            ),
            GET_DEVICE_INFO to objectSchema(),
        )

    /* schema 组装 */
    private fun objectSchema(vararg properties: Pair<String, Map<String, Any>>): Map<String, Any> = mapOf(
        "type" to "object",
        "properties" to properties.toMap(),
    )
}
