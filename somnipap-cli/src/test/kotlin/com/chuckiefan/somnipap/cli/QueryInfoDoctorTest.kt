package com.chuckiefan.somnipap.cli

import com.chuckiefan.somnipap.cli.api.cli.DoctorCommand
import com.chuckiefan.somnipap.cli.api.cli.ImportCommand
import com.chuckiefan.somnipap.cli.api.cli.InfoCommand
import com.chuckiefan.somnipap.cli.api.cli.QueryEventsCommand
import com.chuckiefan.somnipap.cli.api.cli.QueryNightCommand
import com.chuckiefan.somnipap.cli.api.cli.QueryTrendCommand
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import picocli.CommandLine
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.file.Path

/** query / info / doctor 命令:基于一次真实导入后的库 */
class QueryInfoDoctorTest {
    companion object {
        @TempDir
        @JvmStatic
        lateinit var tempDir: Path

        private val dbPath: String
            get() = tempDir.resolve("somnipap.db").toString()

        /* 第一区间覆盖的 PLD 记录条数(3 分钟 ÷ 60 秒) */
        private const val LEAK_RECORDS = 3

        @JvmStatic
        @BeforeAll
        fun importOnce() {
            val card = tempDir.resolve("card")
            S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 2))
            execute(ImportCommand(), "--card", card.toString(), "--db", dbPath, "--archive", tempDir.resolve("archive").toString())
        }

        private fun execute(command: Any, vararg args: String): Pair<Int, String> {
            val cli = CommandLine(command)
            val out = StringWriter()
            val err = StringWriter()
            cli.out = PrintWriter(out)
            cli.err = PrintWriter(err)
            val exitCode = cli.execute(*args)
            return exitCode to (out.toString() + err.toString())
        }
    }

    private fun execute(command: Any, vararg args: String): Pair<Int, String> {
        val cli = CommandLine(command)
        val out = StringWriter()
        val err = StringWriter()
        cli.out = PrintWriter(out)
        cli.err = PrintWriter(err)
        val exitCode = cli.execute(*args)
        return exitCode to (out.toString() + err.toString())
    }

    @Test
    fun `query night 输出汇总指标`() {
        val (exitCode, output) = execute(QueryNightCommand(), S10SyntheticCard.sessionDateOf(0).toString(), "--db", dbPath)

        assertThat(exitCode).isZero()
        assertThat(output).contains("治疗夜 ${S10SyntheticCard.sessionDateOf(0)}")
        assertThat(output).contains("AHI")
        assertThat(output).contains(S10SyntheticCard.ahi(0).toString())
        assertThat(output).contains("未识别标签 0 个")
    }

    @Test
    fun `query night 无数据时报错`() {
        val (exitCode, output) = execute(QueryNightCommand(), "2030-01-01", "--db", dbPath)

        assertThat(exitCode).isNotZero()
        assertThat(output).contains("该夜无数据")
    }

    @Test
    fun `query trend 输出漏气序列`() {
        val (exitCode, output) =
            execute(
                QueryTrendCommand(),
                S10SyntheticCard.sessionDateOf(0).toString(),
                "--interval",
                "3",
                "--channels",
                "leak",
                "--db",
                dbPath,
            )

        assertThat(exitCode).isZero()
        assertThat(output).contains("LEAK")
        /* 3 分钟一个区间:第一段 PLD 的前 3 条记录(每条 60 秒)的漏气均值 */
        assertThat(output).contains(firstBucketLeakMean())
    }

    /* 第一区间(前 3 条 PLD 记录,各 60 秒)的漏气均值文本,与渲染的小数格式一致 */
    private fun firstBucketLeakMean(): String =
        "%.1f".format((S10SyntheticCard.pldLeak(0) + S10SyntheticCard.pldLeak(1) + S10SyntheticCard.pldLeak(2)) / LEAK_RECORDS)

    @Test
    fun `query trend 未知名通道报错`() {
        val (exitCode, output) = execute(
            QueryTrendCommand(),
            S10SyntheticCard.sessionDateOf(0).toString(),
            "--channels",
            "nope",
            "--db",
            dbPath,
        )

        assertThat(exitCode).isNotZero()
        assertThat(output).contains("未知通道")
    }

    @Test
    fun `query events 输出事件清单`() {
        val (exitCode, output) = execute(QueryEventsCommand(), S10SyntheticCard.sessionDateOf(0).toString(), "--db", dbPath)

        assertThat(exitCode).isZero()
        assertThat(output).contains("事件 4 条")
        assertThat(output).contains("阻塞型呼吸暂停")
        assertThat(output).contains("低通气")
        assertThat(output).contains("未分类呼吸暂停")
        assertThat(output).contains("中枢型呼吸暂停")
    }

    @Test
    fun `info 输出设备与覆盖范围`() {
        val (exitCode, output) = execute(InfoCommand(), "--db", dbPath)

        assertThat(exitCode).isZero()
        assertThat(output).contains("ResMed")
        assertThat(output).contains(S10SyntheticCard.SERIAL)
        assertThat(output).contains("共 2 夜")
    }

    @Test
    fun `doctor 输出数据库概况与未识别标签`() {
        val (exitCode, output) = execute(DoctorCommand(), "--db", dbPath)

        assertThat(exitCode).isZero()
        assertThat(output).contains("数据库")
        assertThat(output).contains("数据库完整性:通过")
        assertThat(output).contains("未识别标签:无")
    }

    @Test
    fun `doctor 附卡侧日期范围报告`() {
        val card = tempDir.resolve("card")
        val (exitCode, output) = execute(DoctorCommand(), "--db", dbPath, "--card", card.toString())

        assertThat(exitCode).isZero()
        assertThat(output).contains("PLD 卡上数据")
        assertThat(output).doesNotContain("过期").doesNotContain("保留期")
    }
}
