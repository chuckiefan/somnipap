package com.chuckiefan.somnipap.mcp

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.core.query.TrendSeriesSet
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.mcp.testing.StdioTestClient
import com.chuckiefan.somnipap.mcp.testing.StubSessionQuery
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import tools.jackson.databind.json.JsonMapper
import java.time.LocalDate

/** MCP stdio 契约:初始化握手、工具清单、工具调用与资源读取(内存传输) */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpContractTest {
    private val client = StdioTestClient(StubSessionQuery())
    private val mapper = JsonMapper.builder().build()
    private lateinit var initializeResponse: String

    @BeforeAll
    fun handshake() {
        initializeResponse =
            client.initialize("""{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"test","version":"0"}}""")
                ?: error("服务端关闭")
    }

    @AfterAll
    fun close() {
        client.close()
    }

    @Test
    fun `初始化握手返回夜息服务信息`() {
        val root = mapper.readValue(initializeResponse, Map::class.java)
        val result = root["result"] as Map<*, *>
        assertThat(result["protocolVersion"]).isNotNull
        val serverInfo = result["serverInfo"] as Map<*, *>
        assertThat(serverInfo["name"]).isEqualTo("somnipap")
    }

    @Test
    fun `工具清单包含全部七个工具`() {
        val response = request(2, "tools/list", "{}")
        val result = resultOf(response)
        val tools = result["tools"] as List<*>
        val names = tools.map { (it as Map<*, *>)["name"] }
        assertThat(names).containsExactlyInAnyOrder(
            "list_sessions",
            "get_session_summary",
            "get_session_trends",
            "list_respiratory_events",
            "get_period_statistics",
            "get_therapy_settings",
            "get_device_info",
        )
    }

    @Test
    fun `事件类型枚举与代码里的枚举一致`() {
        val response = request(26, "tools/list", "{}")
        val tools = resultOf(response)["tools"] as List<*>
        val schema =
            tools
                .filterIsInstance<Map<*, *>>()
                .single { it["name"] == "list_respiratory_events" }
                .let { it["inputSchema"] as Map<*, *> }
        val typeProperty = (schema["properties"] as Map<*, *>)["type"] as Map<*, *>
        val enumValues = typeProperty["enum"] as List<*>
        assertThat(enumValues).isEqualTo(RespiratoryEventType.entries.map { it.name })
        assertThat(enumValues).contains("UNCLASSIFIED_APNEA")
    }

    @Test
    fun `设备信息脱敏序列号`() {
        val response = request(3, "tools/call", """{"name":"get_device_info","arguments":{}}""")
        val payload = payloadOf(response)
        assertThat(payload["serial_masked"]).isEqualTo("SN****56")
        val coverage = payload["coverage"] as Map<*, *>
        assertThat(coverage["session_count"]).isEqualTo(2)
    }

    @Test
    fun `夜列表返回两夜与单位元数据`() {
        val response = request(4, "tools/call", """{"name":"list_sessions","arguments":{}}""")
        val payload = payloadOf(response)
        assertThat(payload["count"]).isEqualTo(2)
        assertThat(payload["truncated"]).isEqualTo(false)
        assertThat((payload["units"] as Map<*, *>)["ahi"]).isEqualTo("1/h")
        val nights = payload["nights"] as List<*>
        assertThat((nights[0] as Map<*, *>)["ahi"]).isEqualTo(4.5)
        assertThat(payload.containsKey("hint")).isFalse()
    }

    @Test
    fun `夜列表超限时保留最近的夜并给出续查提示`() {
        val payload = payloadOf(request(22, "tools/call", """{"name":"list_sessions","arguments":{"limit":1}}"""))

        assertThat(payload["count"]).isEqualTo(1)
        assertThat(payload["truncated"]).isEqualTo(true)
        assertThat((payload["nights"] as List<*>).single().toString()).contains("2026-12-01")
        assertThat(payload["hint"].toString()).contains("from/to")
    }

    @Test
    fun `单夜汇总与事件清单`() {
        val summary = payloadOf(request(5, "tools/call", """{"name":"get_session_summary","arguments":{"date":"2026-11-30"}}"""))
        assertThat((summary["summary"] as Map<*, *>)["ahi"]).isEqualTo(4.5)

        val events = payloadOf(request(6, "tools/call", """{"name":"list_respiratory_events","arguments":{"date":"2026-11-30"}}"""))
        assertThat(events["total"]).isEqualTo(2)
        assertThat(events["truncated"]).isEqualTo(false)
    }

    @Test
    fun `跨夜统计给出指标统计`() {
        val response =
            request(
                7,
                "tools/call",
                """{"name":"get_period_statistics","arguments":{"from":"2026-11-30","to":"2026-12-01","metrics":["AHI"]}}""",
            )
        val payload = payloadOf(response)
        val ahi = (payload["metric_statistics"] as Map<*, *>)["AHI"] as Map<*, *>
        assertThat(ahi["mean"]).isEqualTo(5.0)
        assertThat(ahi["unit"]).isEqualTo("1/h")
    }

    @Test
    fun `读取设备概况资源`() {
        val response = request(8, "resources/read", """{"uri":"somnipap://device/info"}""")
        val result = resultOf(response)
        val contents = result["contents"] as List<*>
        val text = (contents[0] as Map<*, *>)["text"].toString()
        assertThat(text).contains("SN****56")
    }

    @Test
    fun `查无该夜返回错误结构与提示`() {
        val response = request(9, "tools/call", """{"name":"get_session_summary","arguments":{"date":"2030-01-01"}}""")
        val payload = payloadOf(response)
        val error = payload["error"] as Map<*, *>
        assertThat(error["code"]).isEqualTo("not_found")
        assertThat(error["hint"]).toString().contains("list_sessions")
    }

    @Test
    fun `坏参数返回无效入参错误`() {
        val response = request(10, "tools/call", """{"name":"get_session_summary","arguments":{"date":"not-a-date"}}""")
        val payload = payloadOf(response)
        val error = payload["error"] as Map<*, *>
        assertThat(error["code"]).isEqualTo("invalid_arguments")
        assertThat(error["hint"]).toString().contains("yyyy-MM-dd")
    }

    @Test
    fun `未知事件类型被 schema 拒绝且合法类型可过滤`() {
        /* schema 的 enum 先行拦截(SDK 层 isError),非法类型不进入业务分发 */
        val rejected =
            resultOf(request(11, "tools/call", """{"name":"list_respiratory_events","arguments":{"date":"2026-11-30","type":"NOPE"}}"""))
        assertThat(rejected["isError"]).isEqualTo(true)
        val text = ((rejected["content"] as List<*>).first() as Map<*, *>)["text"].toString()
        assertThat(text).contains("input validation failed").doesNotContain("invalid_arguments")

        val filtered =
            payloadOf(
                request(20, "tools/call", """{"name":"list_respiratory_events","arguments":{"date":"2026-11-30","type":"HYPOPNEA"}}"""),
            )
        assertThat(filtered["total"]).isEqualTo(1)
        assertThat(filtered["type"]).isEqualTo("HYPOPNEA")
    }

    @Test
    fun `提示模板清单包含睡眠报告`() {
        val response = request(12, "prompts/list", "{}")
        val result = resultOf(response)
        val prompts = result["prompts"] as List<*>
        val names = prompts.map { (it as Map<*, *>)["name"] }
        assertThat(names).containsExactly("sleep-report")
    }

    @Test
    fun `资源模板按治疗日读取夜汇总`() {
        val response = request(14, "resources/read", """{"uri":"somnipap://sessions/2026-11-30/summary"}""")
        val result = resultOf(response)
        val contents = result["contents"] as List<*>
        val payload = mapper.readValue((contents[0] as Map<*, *>)["text"].toString(), Map::class.java)
        assertThat((payload["summary"] as Map<*, *>)["ahi"]).isEqualTo(4.5)
    }

    @Test
    fun `资源模板坏日期返回错误结构`() {
        val response = request(15, "resources/read", """{"uri":"somnipap://sessions/not-a-date/summary"}""")
        val result = resultOf(response)
        val contents = result["contents"] as List<*>
        val payload = mapper.readValue((contents[0] as Map<*, *>)["text"].toString(), Map::class.java)
        assertThat((payload["error"] as Map<*, *>)["code"]).isEqualTo("invalid_arguments")
    }

    @Test
    fun `事件清单分页给出续页偏移`() {
        val first =
            payloadOf(request(16, "tools/call", """{"name":"list_respiratory_events","arguments":{"date":"2026-11-30","limit":1}}"""))
        assertThat(first["truncated"]).isEqualTo(true)
        assertThat(first["next_offset"]).isEqualTo(1)

        val second =
            payloadOf(
                request(17, "tools/call", """{"name":"list_respiratory_events","arguments":{"date":"2026-11-30","limit":1,"offset":1}}"""),
            )
        assertThat((second["events"] as List<*>).size).isEqualTo(1)
        assertThat((second["events"] as List<*>)[0].toString()).contains("HYPOPNEA")
        assertThat(second["next_offset"]).isNull()
    }

    @Test
    fun `治疗设置缺省日期取最新夜`() {
        val response = request(18, "tools/call", """{"name":"get_therapy_settings","arguments":{}}""")
        val payload = payloadOf(response)
        assertThat(payload["date"]).isEqualTo("2026-12-01")
        val settings = payload["settings"] as Map<*, *>
        assertThat(settings["mode"]).isEqualTo("APAP")
    }

    @Test
    fun `统计区间过大给出明确提示`() {
        val response =
            request(
                19,
                "tools/call",
                """{"name":"get_period_statistics","arguments":{"from":"2020-01-01","to":"2026-12-01","metrics":["AHI"]}}""",
            )
        val payload = payloadOf(response)
        assertThat((payload["error"] as Map<*, *>)["code"]).isEqualTo("invalid_arguments")
        assertThat(payload["error"].toString()).contains("400")
    }

    @Test
    fun `资源清单与资源模板各一个`() {
        val resources = resultOf(request(23, "resources/list", "{}"))["resources"] as List<*>
        assertThat(resources.map { (it as Map<*, *>)["uri"] }).containsExactly("somnipap://device/info")

        val templates = resultOf(request(24, "resources/templates/list", "{}"))["resourceTemplates"] as List<*>
        assertThat(templates.map { (it as Map<*, *>)["uriTemplate"] }).containsExactly("somnipap://sessions/{date}/summary")
    }

    @Test
    fun `schema 声明的必填项由 SDK 在分发前校验`() {
        val rejected =
            resultOf(request(25, "tools/call", """{"name":"get_session_summary","arguments":{}}"""))

        assertThat(rejected["isError"]).isEqualTo(true)
        val text = ((rejected["content"] as List<*>).first() as Map<*, *>)["text"].toString()
        assertThat(text).contains("input validation failed")
    }

    @Test
    fun `内部错误不回显原始异常消息`() {
        val failing = object : SessionQuery by StubSessionQuery() {
            override fun sessionDetail(date: LocalDate) = error("查询失败: /Users/someone/.somnipap/somnipap.db")
        }
        val client = StdioTestClient(failing)
        try {
            client.initialize("""{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"t","version":"0"}}""")
            val response = client.request(
                callLine(2, "get_session_summary", """{"date":"2026-11-30"}"""),
            )
            assertThat(response).doesNotContain("/Users/someone")
            val payload = mapper.readValue(response, Map::class.java)["result"] as Map<*, *>
            val text = ((payload["content"] as List<*>).first() as Map<*, *>)["text"].toString()
            val error = mapper.readValue(text, Map::class.java)["error"] as Map<*, *>
            assertThat(error["code"]).isEqualTo("internal_error")
        } finally {
            client.close()
        }
    }

    @Test
    fun `睡眠报告模板内嵌治疗日`() {
        val response = request(13, "prompts/get", """{"name":"sleep-report","arguments":{"date":"2026-11-30"}}""")
        val result = resultOf(response)
        val messages = result["messages"] as List<*>
        val message = messages[0] as Map<*, *>
        assertThat(message["role"]).isEqualTo("user")
        val content = message["content"] as Map<*, *>
        assertThat(content["text"].toString()).contains("2026-11-30")
    }

    @Test
    fun `趋势响应带夜起点作时间锚点`() {
        val payload = payloadOf(request(27, "tools/call", """{"name":"get_session_trends","arguments":{"date":"2026-11-30"}}"""))

        /* 第 i 个点覆盖 [start_at + i × interval_minutes, start_at + (i + 1) × interval_minutes) */
        assertThat(payload["interval_minutes"]).isEqualTo(5)
        assertThat(payload["start_at"]).isEqualTo("2026-11-30T21:30:05")
        val series = (payload["series"] as List<*>).single() as Map<*, *>
        assertThat(series["channel"]).isEqualTo("LEAK")
        assertThat((series["points"] as List<*>).single()).isEqualTo(12.5)
    }

    @Test
    fun `趋势工具描述说明时间锚点的用法`() {
        val tools = resultOf(request(28, "tools/list", "{}"))["tools"] as List<*>
        val trends = tools.filterIsInstance<Map<*, *>>().single { it["name"] == "get_session_trends" }

        assertThat(trends["description"].toString()).contains("start_at").contains("interval_minutes")

        /* 锚点缺失时模型无从定位钟点,描述须说明 */
        assertThat(trends["description"].toString()).contains("start_at 为 null")
    }

    @Test
    fun `夜起点未知时趋势响应的 start_at 为空`() {
        /* 夜起点缺失的查询桩:趋势结果的时间锚点为 null */
        val unknownAnchor =
            object : SessionQuery by StubSessionQuery() {
                override fun trendSeries(date: LocalDate, channels: Collection<TrendChannel>, intervalMinutes: Int): TrendSeriesSet? =
                    StubSessionQuery().trendSeries(date, channels, intervalMinutes)?.copy(startAt = null)
            }
        val client = StdioTestClient(unknownAnchor)
        try {
            client.initialize("""{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"t","version":"0"}}""")
            val response = client.request(callLine(2, "get_session_trends", """{"date":"2026-11-30"}""")) ?: error("服务端关闭")
            val body = bodyOfLine(response)

            /* 键恒存在、值为 JSON null */
            assertThat(body.containsKey("start_at")).isTrue()
            assertThat(body["start_at"]).isNull()
            assertThat(body["interval_minutes"]).isEqualTo(5)
        } finally {
            client.close()
        }
    }

    /* 请求行拼装与响应解析 */
    private fun request(id: Int, method: String, params: String): String =
        client.request("""{"jsonrpc":"2.0","id":$id,"method":"$method","params":$params}""") ?: error("服务端关闭")

    /* tools/call 请求行(自建客户端的测试用) */
    private fun callLine(id: Int, name: String, args: String): String =
        """{"jsonrpc":"2.0","id":$id,"method":"tools/call","params":{"name":"$name","arguments":$args}}"""

    /* 自建客户端的响应行里取业务载荷 */
    private fun bodyOfLine(response: String): Map<*, *> {
        val result = mapper.readValue(response, Map::class.java)["result"] as Map<*, *>
        val text = ((result["content"] as List<*>).first() as Map<*, *>)["text"].toString()
        return mapper.readValue(text, Map::class.java)
    }

    private fun resultOf(response: String): Map<*, *> = mapper.readValue(response, Map::class.java)["result"] as Map<*, *>

    private fun payloadOf(response: String): Map<*, *> {
        val result = resultOf(response)
        val content = result["content"] as List<*>
        val text = (content[0] as Map<*, *>)["text"].toString()
        return mapper.readValue(text, Map::class.java)
    }
}
