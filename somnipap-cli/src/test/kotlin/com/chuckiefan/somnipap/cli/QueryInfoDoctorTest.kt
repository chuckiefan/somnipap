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
        val (exitCode, output) = execute(QueryNightCommand(), "2026-11-30", "--db", dbPath)

        assertThat(exitCode).isZero()
        assertThat(output).contains("治疗夜 2026-11-30")
        assertThat(output).contains("AHI")
        assertThat(output).contains("4.5")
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
        val (exitCode, output) = execute(QueryTrendCommand(), "2026-11-30", "--interval", "5", "--db", dbPath)

        assertThat(exitCode).isZero()
        assertThat(output).contains("LEAK")
        /* PLD 样本 12 秒,聚合 5 分钟后只有第 0 个区间有值 */
        assertThat(output).contains("12.5")
    }

    @Test
    fun `query trend 未知名通道报错`() {
        val (exitCode, output) = execute(QueryTrendCommand(), "2026-11-30", "--channels", "nope", "--db", dbPath)

        assertThat(exitCode).isNotZero()
        assertThat(output).contains("未知通道")
    }

    @Test
    fun `query events 输出事件清单`() {
        val (exitCode, output) = execute(QueryEventsCommand(), "2026-11-30", "--db", dbPath)

        assertThat(exitCode).isZero()
        assertThat(output).contains("事件 3 条")
        assertThat(output).contains("阻塞型呼吸暂停")
        assertThat(output).contains("低通气")
        assertThat(output).contains("陈-施呼吸周期")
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
    fun `doctor 附卡侧保留期检查`() {
        val card = tempDir.resolve("card")
        val (exitCode, output) = execute(DoctorCommand(), "--db", dbPath, "--card", card.toString())

        assertThat(exitCode).isZero()
        assertThat(output).contains("PLD")
    }
}
