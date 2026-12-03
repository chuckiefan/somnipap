package com.chuckiefan.somnipap.mcp.api.sdk

import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.mcp.biz.action.DeviceInfoToolAction
import com.chuckiefan.somnipap.mcp.biz.action.ListSessionsToolAction
import com.chuckiefan.somnipap.mcp.biz.action.PeriodStatisticsToolAction
import com.chuckiefan.somnipap.mcp.biz.action.RespiratoryEventsToolAction
import com.chuckiefan.somnipap.mcp.biz.action.SessionSummaryToolAction
import com.chuckiefan.somnipap.mcp.biz.action.SessionTrendsToolAction
import com.chuckiefan.somnipap.mcp.biz.action.SleepReportPromptAction
import com.chuckiefan.somnipap.mcp.biz.action.TherapySettingsToolAction
import com.chuckiefan.somnipap.mcp.biz.action.ToolAction
import com.chuckiefan.somnipap.mcp.biz.catalog.ToolCatalog
import com.chuckiefan.somnipap.mcp.biz.exceptions.McpArgumentException
import com.chuckiefan.somnipap.mcp.biz.factory.McpResponseFactory
import io.modelcontextprotocol.json.McpJsonDefaults
import io.modelcontextprotocol.server.McpServer
import io.modelcontextprotocol.server.McpServerFeatures
import io.modelcontextprotocol.server.McpSyncServer
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider
import io.modelcontextprotocol.spec.McpSchema
import io.modelcontextprotocol.spec.McpServerTransportProvider
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch

/**
 * 夜息 MCP 服务装配:七个查询工具 + 两个资源,官方 SDK 同步 API(决策 D8)。
 * [start] 给定传输即装配返回;[serveStdio] 走 stdio 并阻塞到客户端断开。
 */
class SomniPapMcpServer(private val query: SessionQuery) {
    /** 装配并启动服务(传输为 stdio 时本方法返回后服务在后台线程处理请求) */
    /* SDK 的 tools 形参是 vararg;specs 数量固定为 7,展开为唯一可行传法,函数级豁免该规则 */
    @Suppress("SpreadOperator")
    fun start(transport: McpServerTransportProvider): McpSyncServer = McpServer
        .sync(transport)
        .serverInfo(SERVER_NAME, SERVER_VERSION)
        .capabilities(McpSchema.ServerCapabilities.builder().tools(true).resources(false, false).prompts(true).build())
        .instructions(INSTRUCTIONS)
        .tools(*toolSpecs())
        .resources(resourceSpec())
        .resourceTemplates(resourceTemplatesSpec())
        .prompts(*promptSpecs())
        .build()

    /* 七个工具的规格:目录给名字与 schema,action 给实现 */
    private fun toolSpecs(): Array<McpServerFeatures.SyncToolSpecification> {
        val actions =
            mapOf(
                ToolCatalog.LIST_SESSIONS to ListSessionsToolAction(query),
                ToolCatalog.GET_SESSION_SUMMARY to SessionSummaryToolAction(query),
                ToolCatalog.GET_SESSION_TRENDS to SessionTrendsToolAction(query),
                ToolCatalog.LIST_RESPIRATORY_EVENTS to RespiratoryEventsToolAction(query),
                ToolCatalog.GET_PERIOD_STATISTICS to PeriodStatisticsToolAction(query),
                ToolCatalog.GET_THERAPY_SETTINGS to TherapySettingsToolAction(query),
                ToolCatalog.GET_DEVICE_INFO to DeviceInfoToolAction(query),
            )
        return actions.entries
            .map { (name, action) -> toolSpec(name, action) }
            .toTypedArray()
    }

    /* 单工具规格 */
    private fun toolSpec(
        name: String,
        action: com.chuckiefan.somnipap.mcp.biz.action.ToolAction,
    ): McpServerFeatures.SyncToolSpecification {
        val tool =
            McpSchema.Tool
                .builder(name, emptyMap())
                .description(DESCRIPTIONS[name] ?: "")
                .inputSchema(ToolCatalog.inputSchemas[name] ?: emptyMap())
                .build()
        return McpServerFeatures.SyncToolSpecification(tool) { _, request -> dispatch(action, request) }
    }

    /* 工具调用分发:入参错误与内部错误都翻译为统一错误结构 */
    private fun dispatch(
        action: com.chuckiefan.somnipap.mcp.biz.action.ToolAction,
        request: McpSchema.CallToolRequest,
    ): McpSchema.CallToolResult = try {
        action.call(request.arguments() ?: emptyMap())
    } catch (e: McpArgumentException) {
        McpResponseFactory.argumentError(e)
    } catch (e: Exception) {
        McpResponseFactory.internalError(e)
    }

    /* 提示模板:单夜睡眠报告 */
    @Suppress("SpreadOperator")
    private fun promptSpecs(): Array<McpServerFeatures.SyncPromptSpecification> {
        val prompt =
            McpSchema.Prompt
                .builder(PROMPT_SLEEP_REPORT)
                .description("生成单夜睡眠报告:按固定结构汇总 AHI、事件、漏气与压力")
                .arguments(
                    listOf(
                        McpSchema.PromptArgument
                            .builder("date")
                            .description("治疗日 yyyy-MM-dd;省略则取最近一晚")
                            .required(false)
                            .build(),
                    ),
                ).build()
        val action = SleepReportPromptAction()
        return arrayOf(McpServerFeatures.SyncPromptSpecification(prompt) { _, request -> action.call(request) })
    }

    /* 资源:设备概况(静态) */
    private fun resourceSpec(): McpServerFeatures.SyncResourceSpecification {
        val resource =
            McpSchema.Resource
                .builder(DEVICE_INFO_URI, "设备概况")
                .description("脱敏设备标识与数据覆盖范围")
                .mimeType("application/json")
                .build()
        return McpServerFeatures.SyncResourceSpecification(resource) { _, _ ->
            deviceResult()
        }
    }

    /* 资源模板:某夜汇总 */
    private fun resourceTemplatesSpec(): McpServerFeatures.SyncResourceTemplateSpecification {
        val template =
            McpSchema.ResourceTemplate
                .builder(SESSION_SUMMARY_TEMPLATE, "某夜汇总")
                .description("somnipap://sessions/{date}/summary,date 为治疗日 yyyy-MM-dd")
                .mimeType("application/json")
                .build()
        return McpServerFeatures.SyncResourceTemplateSpecification(template) { _, request ->
            templateResult(request.uri())
        }
    }

    /* 设备概况资源:错误同样翻译为统一结构(以错误 JSON 作为资源内容) */
    private fun deviceResult(): McpSchema.ReadResourceResult = try {
        textResult(DEVICE_INFO_URI, DeviceInfoToolAction(query).call(emptyMap()))
    } catch (e: Exception) {
        textResult(DEVICE_INFO_URI, McpResponseFactory.internalError(e))
    }

    /* 模板资源读取:URI 中段为治疗日;入参错误与内部错误翻译为统一结构 */
    private fun templateResult(uri: String): McpSchema.ReadResourceResult = try {
        textResult(uri, SessionSummaryToolAction(query).call(mapOf(DATE_ARGUMENT to uriDate(uri))))
    } catch (e: McpArgumentException) {
        textResult(uri, McpResponseFactory.argumentError(e))
    } catch (e: Exception) {
        textResult(uri, McpResponseFactory.internalError(e))
    }

    /* 模板 URI 形如 somnipap://sessions/{date}/summary,取中段 */
    private fun uriDate(uri: String): String = uri.removePrefix(TEMPLATE_PREFIX).removeSuffix("/summary")

    /* 工具结果转资源内容(JSON 文本) */
    private fun textResult(uri: String, result: McpSchema.CallToolResult): McpSchema.ReadResourceResult {
        val text = (result.content.first() as McpSchema.TextContent).text()
        val contents = McpSchema.TextResourceContents.builder(uri, text).mimeType("application/json").build()
        return McpSchema.ReadResourceResult.builder(listOf(contents)).build()
    }

    private companion object {
        const val SERVER_NAME = "somnipap"

        const val SERVER_VERSION = "0.1.0"

        const val DEVICE_INFO_URI = "somnipap://device/info"

        const val SESSION_SUMMARY_TEMPLATE = "somnipap://sessions/{date}/summary"

        const val TEMPLATE_PREFIX = "somnipap://sessions/"

        const val DATE_ARGUMENT = "date"

        const val PROMPT_SLEEP_REPORT = "sleep-report"

        const val INSTRUCTIONS: String =
            "夜息:睡眠呼吸机数据查询。治疗夜按正午切分(正午到次日正午);先用 list_sessions " +
                "查看数据范围,再按需取单夜汇总、趋势或事件;所有数值字段带单位(cmH2O 压力、L/min 漏气)。"

        val DESCRIPTIONS: Map<String, String> =
            mapOf(
                ToolCatalog.LIST_SESSIONS to "夜列表:日期、使用时长、AHI 概览(模型的首选入口)",
                ToolCatalog.GET_SESSION_SUMMARY to "单夜总览:全部汇总指标与当日治疗设置",
                ToolCatalog.GET_SESSION_TRENDS to "单夜聚合趋势:指定通道按分钟区间归并的序列",
                ToolCatalog.LIST_RESPIRATORY_EVENTS to "单夜呼吸事件清单:时刻、类型与时长",
                ToolCatalog.GET_PERIOD_STATISTICS to "跨夜统计:逐夜序列与所选指标的均值/中位数",
                ToolCatalog.GET_THERAPY_SETTINGS to "治疗设置:模式、压力上下限与 EPR(可省日期取最新夜)",
                ToolCatalog.GET_DEVICE_INFO to "设备概况:脱敏序列号、数据覆盖范围与最近导入时间",
            )
    }
}

/**
 * stdio 服务的生命周期:客户端进程拉起本服务,初始化握手后按需调用;
 * 标准输入关闭(客户端退出)时本函数返回,进程随之结束。
 */
fun serveStdio(query: SessionQuery, input: InputStream = System.`in`, output: OutputStream = System.out): McpSyncServer {
    val eof = CountDownLatch(1)
    val provider =
        StdioServerTransportProvider(McpJsonDefaults.getMapper(), EofCallbackInputStream(input) { eof.countDown() }, output)
    val server = SomniPapMcpServer(query).start(provider)
    eof.await()
    return server
}

/* 输入结束的信号流:读到 EOF 时触发回调(stdio 客户端退出即服务结束) */
class EofCallbackInputStream(delegate: InputStream, private val onEof: Runnable) : FilterInputStream(delegate) {
    override fun read(): Int {
        val value = super.read()
        if (value == EOF) {
            onEof.run()
        }
        return value
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val count = super.read(b, off, len)
        if (count == EOF) {
            onEof.run()
        }
        return count
    }

    private companion object {
        const val EOF = -1
    }
}
