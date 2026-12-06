package com.chuckiefan.somnipap.cli

import com.chuckiefan.somnipap.cli.api.cli.ImportCommand
import com.chuckiefan.somnipap.mcp.testing.StdioTestClient
import com.chuckiefan.somnipap.store.api.sdk.SomniPapStore
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import picocli.CommandLine
import tools.jackson.databind.json.JsonMapper
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.file.Files
import java.nio.file.Path

/**
 * 真实卡全链路验证入口:对真实 SD 卡副本经 CLI 跑 dry-run、首次导入与增量导入(临时库与
 * 临时归档),再经 stdio 服务逐个调用七个查询工具,最后只输出计数、耗时与字节数,供与首轮
 * 普查结果做一次性人工比对。
 *
 * 真实卡不在版本库中。验证方式:
 *
 * ```
 * ./gradlew :somnipap-cli:test -Dsomnipap.card=<卡根目录>
 * ```
 *
 * 相对路径按仓库根目录解析。未提供该属性时本测试自动跳过;提供了路径但目录不存在时测试失败。
 * 导入报告与 dry-run 清单的头行带真实序列号,逐夜行与工具返回带逐夜数值,均属个人健康数据:
 * 命令输出与工具返回只在内存里断言,绝不打印、绝不落盘,断言消息只带退出码、计数或固定文案。
 */
class RealCardFullChainTest {
    @TempDir
    lateinit var tempDir: Path

    private val mapper = JsonMapper.builder().build()

    private var nextRequestId = 1

    @Test
    fun `真实卡全链路验证`() {
        val card = System.getProperty("somnipap.card")
        Assumptions.assumeTrue(card != null, "未提供 -Dsomnipap.card,跳过真实卡全链路验证")

        /* 显式给了路径却不存在,是使用上的错误,必须失败而不是当作跳过 */
        val root = Path.of(card)
        check(Files.isDirectory(root)) { "卡根目录不存在:$card" }
        val db = tempDir.resolve("somnipap.db")
        val archive = tempDir.resolve("archive")

        val dryRun = dryRunPhase(root)
        val first = importPhase(root, db, archive)
        val second = importPhase(root, db, archive)
        assertImportCounts(dryRun, first, second)
        val mcp = mcpPhase(db)

        printSummary(ChainOutcome(dryRun, first, second, mcp), db)
    }

    /* dry-run 阶段:断言退出码与首尾行结构,返回治疗夜数、闲置天数与耗时 */
    private fun dryRunPhase(root: Path): DryRunOutcome {
        val startedAt = System.nanoTime()
        val (exitCode, output) = execute(root, "--dry-run")
        val durationMs = elapsedMs(startedAt)
        check(exitCode == 0) { "dry-run 退出码 $exitCode" }
        val lines = output.lines().filter { it.isNotBlank() }
        val nights = lines.count { NIGHT_LINE.containsMatchIn(it) }
        check(nights > 0) { "dry-run 没有匹配到治疗夜行" }
        val idle = IDLE_LINE.matchEntire(lines.last())
        check(idle != null) { "dry-run 末行不是闲置治疗日行" }
        return DryRunOutcome(nights, idle.groupValues[1].toInt(), durationMs)
    }

    /* 导入阶段:断言退出码与总览行格式,返回计数与耗时(总览行带序列号,绝不打印) */
    private fun importPhase(root: Path, db: Path, archive: Path): ImportOutcome {
        val startedAt = System.nanoTime()
        val (exitCode, output) = execute(root, "--db", db.toString(), "--archive", archive.toString())
        val durationMs = elapsedMs(startedAt)
        check(exitCode == 0) { "import 退出码 $exitCode" }
        val summaryLine = output.lines().first { it.isNotBlank() }
        val match = SUMMARY_LINE.find(summaryLine)
        check(match != null) { "导入报告第一行不是预期的总览格式" }
        val counts = match.groupValues
        return ImportOutcome(counts[1].toInt(), counts[2].toInt(), counts[3].toInt(), counts[4].toInt(), durationMs)
    }

    /* 两次导入的计数断言:首次新夜等于总夜数且无跳过,增量导入全部跳过 */
    private fun assertImportCounts(dryRun: DryRunOutcome, first: ImportOutcome, second: ImportOutcome) {
        assertThat(first.imported).withFailMessage("首次导入的新夜数应等于总夜数").isEqualTo(first.total)
        assertThat(first.skipped).withFailMessage("首次导入不应有跳过").isZero()
        assertThat(first.imported).withFailMessage("首次导入的新夜数应等于 dry-run 的治疗夜数").isEqualTo(dryRun.nights)
        assertThat(second.imported).withFailMessage("增量导入不应有新夜").isZero()
        assertThat(second.refreshed).withFailMessage("增量导入不应有刷新").isZero()
        assertThat(second.skipped).withFailMessage("增量导入的跳过数应等于总夜数").isEqualTo(first.total)
    }

    /* MCP 阶段:经 serve 同款装配拉起 stdio 服务,握手后逐工具调用,客户端随 finally 关闭 */
    private fun mcpPhase(db: Path): McpOutcome {
        val startedAt = System.nanoTime()
        val client = StdioTestClient(SomniPapStore(db).query())
        try {
            val chosen = runToolCalls(client)
            return McpOutcome(chosen.index, chosen.leakPoints, chosen.eventTotal, elapsedMs(startedAt))
        } finally {
            client.close()
        }
    }

    /* 工具调用序列:先初始化握手,再发 tools/list 确认清单,逐个调用并断言 */
    private fun runToolCalls(client: StdioTestClient): ChosenNight {
        assertHandshake(client)
        assertToolCatalog(client)
        assertSessionsNonEmpty(client)
        val dates = sessionDates(client)
        val chosen = probeNight(client, dates)
        verifyToolReturns(client, chosen, dates)
        return chosen
    }

    /* 初始化握手:按 MCP 规范在工具调用前完成,回包应是夜息服务信息 */
    private fun assertHandshake(client: StdioTestClient) {
        val response = client.initialize(INITIALIZE_PARAMS) ?: error("服务端关闭")
        val serverInfo = resultOf(response)["serverInfo"] as? Map<*, *>
        assertThat(serverInfo?.get("name")).withFailMessage("握手应返回夜息服务信息").isEqualTo("somnipap")
    }

    /* 工具清单先行:七个工具的名称齐全,参数名以清单 schema 为准 */
    private fun assertToolCatalog(client: StdioTestClient) {
        val result = resultOf(requestLine(client, "tools/list", "{}"))
        val names = (result["tools"] as List<*>).map { (it as Map<*, *>)["name"] }
        assertThat(names).containsExactlyInAnyOrder(*TOOL_NAMES)
    }

    /* list_sessions({}):夜列表非空 */
    private fun assertSessionsNonEmpty(client: StdioTestClient) {
        val payload = callTool(client, "list_sessions", "{}")
        val nights = payload["nights"] as? List<*>
        assertThat(nights != null).withFailMessage("list_sessions 应返回夜列表").isTrue()
        assertThat(nights?.isNotEmpty() == true).withFailMessage("夜列表不应为空").isTrue()
    }

    /* 夜检索清单:最近最多 100 夜的治疗日(升序);日期只用作后续工具入参与统计区间 */
    private fun sessionDates(client: StdioTestClient): List<String> {
        val payload = callTool(client, "list_sessions", """{"limit":$NIGHT_SEARCH_LIMIT}""")
        return (payload["nights"] as List<*>).map { (it as Map<*, *>)["date"].toString() }
    }

    /* 样夜探测:逐夜试到同时有事件与 LEAK 趋势为止;日期只进工具入参,不进任何输出 */
    private fun probeNight(client: StdioTestClient, dates: List<String>): ChosenNight {
        dates.forEachIndexed { index, date ->
            val events = callTool(client, "list_respiratory_events", """{"date":"$date"}""")
            val eventTotal = (events["total"] as? Number)?.toInt() ?: 0
            if (eventTotal <= 0) {
                return@forEachIndexed
            }
            val trends = callTool(client, "get_session_trends", """{"date":"$date","channels":["LEAK"]}""")
            val leakPoints = leakPointCount(trends)
            if (leakPoints > 0) {
                return ChosenNight(index, date, eventTotal, leakPoints)
            }
        }
        error("最近 $NIGHT_SEARCH_LIMIT 夜里没有同时有事件与 LEAK 趋势的夜")
    }

    /* 其余工具逐个调用:设备信息、样夜汇总、区间统计与治疗设置(只在结构与计数上断言) */
    private fun verifyToolReturns(client: StdioTestClient, chosen: ChosenNight, dates: List<String>) {
        val info = callTool(client, "get_device_info", "{}")
        assertThat(info.isNotEmpty()).withFailMessage("get_device_info 应有返回").isTrue()

        val summary = callTool(client, "get_session_summary", """{"date":"${chosen.date}"}""")
        val summaryBlock = summary["summary"] as? Map<*, *>
        assertThat(summaryBlock != null).withFailMessage("样夜应有汇总块").isTrue()
        /* 键恒存在、值可为 JSON null,断言取值是数值而不是只看键 */
        assertThat(summaryBlock?.get("ahi")).withFailMessage("汇总里应有 AHI 数值").isInstanceOf(Number::class.java)

        val statistics =
            callTool(client, "get_period_statistics", """{"from":"${dates.first()}","to":"${dates.last()}"}""")
        assertThat(statistics["metric_statistics"] != null).withFailMessage("区间统计应有返回").isTrue()

        val settings = callTool(client, "get_therapy_settings", """{"date":"${chosen.date}"}""")
        assertThat(settings["settings"] != null).withFailMessage("样夜应有治疗设置").isTrue()
    }

    /* LEAK 序列的点数;结构意外时按 0 处理,由探测循环换下一夜 */
    private fun leakPointCount(trends: Map<*, *>): Int {
        val series = trends["series"] as? List<*> ?: return 0
        val leak = series.firstOrNull() as? Map<*, *> ?: return 0
        return (leak["count"] as? Number)?.toInt() ?: 0
    }

    /* 拼一条 JSON-RPC 请求行并读回响应行(限时由测试客户端兜底) */
    private fun requestLine(client: StdioTestClient, method: String, params: String): String =
        client.request("""{"jsonrpc":"2.0","id":${nextRequestId++},"method":"$method","params":$params}""")
            ?: error("服务端关闭")

    /* 一次 tools/call:断言无 SDK 层错误与业务 error 字段后解析业务载荷
     * (SDK 的 CallToolResult 默认 isError=false,成功路径不能断言它缺席) */
    private fun callTool(client: StdioTestClient, name: String, arguments: String): Map<*, *> {
        val result = resultOf(requestLine(client, "tools/call", """{"name":"$name","arguments":$arguments}"""))
        assertThat(result["isError"]).withFailMessage("$name 不应有 SDK 层错误").isNotEqualTo(true)
        val content = result["content"] as List<*>
        val payload = mapper.readValue((content[0] as Map<*, *>)["text"].toString(), Map::class.java)
        assertThat(payload.containsKey("error")).withFailMessage("$name 不应有业务错误字段").isFalse()
        return payload
    }

    /* 响应行里的 result 对象 */
    private fun resultOf(response: String): Map<*, *> = mapper.readValue(response, Map::class.java)["result"] as Map<*, *>

    /* 汇总打印:只输出治疗夜数、闲置天数、导入计数与耗时、样夜计数、数据库字节数与堆上限 */
    private fun printSummary(outcome: ChainOutcome, db: Path) {
        println("真实卡全链路验证汇总(仅计数/耗时/字节):")
        println(
            "  dry-run:治疗夜 ${outcome.dryRun.nights} 夜,未成夜的无使用治疗日 ${outcome.dryRun.idleDays} 天," +
                "耗时 ${outcome.dryRun.durationMs} ms",
        )
        println(
            "  首次导入:新夜 ${outcome.first.imported},刷新 ${outcome.first.refreshed},跳过 ${outcome.first.skipped}," +
                "共 ${outcome.first.total} 夜,耗时 ${outcome.first.durationMs} ms",
        )
        println(
            "  增量导入:新夜 ${outcome.second.imported},刷新 ${outcome.second.refreshed},跳过 ${outcome.second.skipped}," +
                "耗时 ${outcome.second.durationMs} ms",
        )
        println(
            "  MCP:样夜序号 ${outcome.mcp.chosenIndex},LEAK 趋势点 ${outcome.mcp.leakPoints}," +
                "样夜事件 ${outcome.mcp.eventTotal} 条,七个工具总耗时 ${outcome.mcp.durationMs} ms",
        )
        println("  数据库文件 ${Files.size(db)} 字节;堆上限 ${Runtime.getRuntime().maxMemory()} 字节")
    }

    /* 经 CLI 执行 import 命令;输出只进内存供断言,绝不打印或落盘 */
    private fun execute(card: Path, vararg args: String): Pair<Int, String> {
        val command = CommandLine(ImportCommand())
        command.executionExceptionHandler = messageOnlyHandler()
        val out = StringWriter()
        val err = StringWriter()
        command.out = PrintWriter(out)
        command.err = PrintWriter(err)
        val exitCode = command.execute("--card", card.toString(), *args)
        return exitCode to (out.toString() + err.toString())
    }

    /* 起始到当前的毫秒数 */
    private fun elapsedMs(startedAt: Long): Long = (System.nanoTime() - startedAt) / 1_000_000

    private companion object {
        /* 初始化握手参数(与 MCP 契约测试一致) */
        const val INITIALIZE_PARAMS = """{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"test","version":"0"}}"""

        /* dry-run 的治疗夜行(日期后两个空格)与末尾闲置行 */
        val NIGHT_LINE: Regex = Regex("""^\d{4}-\d{2}-\d{2}  文件 """)

        val IDLE_LINE: Regex = Regex("""未成夜的无使用治疗日 (\d+) 天""")

        /* 导入报告总览行(前置的设备序列号不进断言) */
        val SUMMARY_LINE: Regex = Regex("""新夜 (\d+),刷新 (\d+),跳过 (\d+)\(共 (\d+) 夜\)""")

        /* 七个查询工具名(tools/list 的结构断言) */
        val TOOL_NAMES = arrayOf(
            "list_sessions",
            "get_session_summary",
            "get_session_trends",
            "list_respiratory_events",
            "get_period_statistics",
            "get_therapy_settings",
            "get_device_info",
        )

        /* 夜检索上限:取 list_sessions 允许的最大夜数 */
        const val NIGHT_SEARCH_LIMIT = 100
    }
}

/* dry-run 阶段结果 */
private data class DryRunOutcome(val nights: Int, val idleDays: Int, val durationMs: Long)

/* 单次导入阶段结果 */
private data class ImportOutcome(val imported: Int, val refreshed: Int, val skipped: Int, val total: Int, val durationMs: Long)

/* 样夜探测结果(日期只在后续工具入参里使用,不进入任何输出) */
private data class ChosenNight(val index: Int, val date: String, val eventTotal: Int, val leakPoints: Int)

/* MCP 阶段结果 */
private data class McpOutcome(val chosenIndex: Int, val leakPoints: Int, val eventTotal: Int, val durationMs: Long)

/* 全链路各阶段结果(仅计数与耗时) */
private data class ChainOutcome(val dryRun: DryRunOutcome, val first: ImportOutcome, val second: ImportOutcome, val mcp: McpOutcome)
