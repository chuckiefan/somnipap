package com.chuckiefan.somnipap.cli

import com.chuckiefan.somnipap.cli.api.cli.ImportCommand
import com.chuckiefan.somnipap.mcp.testing.StdioTestClient
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import com.chuckiefan.somnipap.store.api.sdk.SomniPapStore
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import picocli.CommandLine
import tools.jackson.databind.json.JsonMapper
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.file.Path

/** serve 端到端:真实导入合成卡后,经 serveStdio 的 stdio 会话查询真实数据 */
class ServeEndToEndTest {
    companion object {
        @TempDir
        @JvmStatic
        lateinit var tempDir: Path

        private lateinit var store: SomniPapStore

        private lateinit var client: StdioTestClient

        private val mapper = JsonMapper.builder().build()

        private var nextRequestId = 10

        @JvmStatic
        @BeforeAll
        fun importOnce() {
            val card = tempDir.resolve("card")
            S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 2))
            val command = CommandLine(ImportCommand())
            val sink = PrintWriter(StringWriter())
            command.out = sink
            command.err = sink
            val exitCode =
                command.execute(
                    "--card",
                    card.toString(),
                    "--db",
                    tempDir.resolve("somnipap.db").toString(),
                    "--archive",
                    tempDir.resolve("archive").toString(),
                )
            check(exitCode == 0) { "导入失败,退出码 $exitCode" }
            store = SomniPapStore(tempDir.resolve("somnipap.db"))
            client = StdioTestClient(store.query())
        }

        @JvmStatic
        @AfterAll
        fun close() {
            client.close()
        }

        /* 发一次 tools/call 并解析出业务载荷 */
        private fun call(name: String, arguments: String): Map<*, *> {
            val id = nextRequestId++
            val line =
                client.request("""{"jsonrpc":"2.0","id":$id,"method":"tools/call","params":{"name":"$name","arguments":$arguments}}""")
                    ?: error("服务端关闭")
            val result = mapper.readValue(line, Map::class.java)["result"] as Map<*, *>
            val content = result["content"] as List<*>
            val text = (content[0] as Map<*, *>)["text"].toString()
            return mapper.readValue(text, Map::class.java)
        }

        /* 每个用例独立握手,互不依赖执行顺序 */
        private fun initialize() {
            client.initialize("""{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"e2e","version":"0"}}""")
        }
    }

    @Test
    fun `stdio 会话走通握手到单夜查询`() {
        initialize()

        val sessions = call("list_sessions", "{}")
        assertThat(sessions["count"]).isEqualTo(2)

        val summary = call("get_session_summary", """{"date":"2026-11-30"}""")
        assertThat((summary["summary"] as Map<*, *>)["ahi"]).isEqualTo(4.5)
    }

    @Test
    fun `stdio 会话设备信息脱敏真实序列号`() {
        initialize()

        val info = call("get_device_info", "{}")
        assertThat(info["serial_masked"]).isEqualTo("12****78")
        assertThat(info.toString()).doesNotContain(S10SyntheticCard.SERIAL)
    }
}
