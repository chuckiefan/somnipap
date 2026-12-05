package com.chuckiefan.somnipap.cli

import com.chuckiefan.somnipap.cli.api.cli.ImportCommand
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import picocli.CommandLine
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.roundToInt

/** import 命令:dry-run 清单与真实导入(幂等跳过) */
class ImportCommandTest {
    @TempDir
    lateinit var tempDir: Path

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

    private fun dbPath(): String = tempDir.resolve("somnipap.db").toString()

    private fun archivePath(): String = tempDir.resolve("archive").toString()

    @Test
    fun `dry-run 按新格式打印逐夜清单`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card)

        val (exitCode, output) = execute(card, "--dry-run")

        assertThat(exitCode).isZero()
        assertThat(output).contains("ResMed", S10SyntheticCard.SERIAL)
        /* 第二行:第一夜的逐夜清单(文件构成、空段、使用时长、AHI、趋势与事件计数) */
        assertThat(secondLineOf(output)).isEqualTo(expectedFirstNightLine())
        assertThat(lastLineOf(output)).isEqualTo("未成夜的无使用治疗日 1 天")
    }

    @Test
    fun `dry-run 列出未识别标签`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(
            card,
            S10SyntheticCard.Options(unknownSignalLabel = "Foo", unknownEventText = "Snore"),
        )

        val (exitCode, output) = execute(card, "--dry-run")

        assertThat(exitCode).isZero()
        /* 三夜各一行以 未识别 3 结尾:未识别信号在两段有记录的 PLD,未识别事件在第一段 EVE */
        assertThat(output.lines().filter { it.endsWith("未识别 ${UNKNOWN_PER_NIGHT}") }).hasSize(3)
        assertThat(output.lines()).anyMatch { it.startsWith("    未识别 signal \"Foo\"(") }
        assertThat(output.lines()).anyMatch { it.startsWith("    未识别 event \"Snore\"(") }
    }

    @Test
    fun `未识别设备的卡报错退出`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1, withoutStr = true))

        val (exitCode, output) = execute(card, "--dry-run")

        assertThat(exitCode).isNotZero()
        assertThat(output).contains("未识别")
    }

    @Test
    fun `STR 损坏的卡报解析失败而不是未识别`() {
        val card = tempDir.resolve("card")
        Files.createDirectories(card)
        Files.write(card.resolve("STR.edf"), "not-an-edf".toByteArray())

        val (exitCode, output) = execute(card, "--dry-run")

        assertThat(exitCode).isEqualTo(1)
        assertThat(output).contains("执行失败:STR.edf 无法解析").doesNotContain("未识别", "\tat ")
    }

    @Test
    fun `STR 缺序列号的卡报解析失败而不是未识别`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1, strWithoutSerial = true))

        val (exitCode, output) = execute(card, "--dry-run")

        assertThat(exitCode).isEqualTo(1)
        assertThat(output).contains("执行失败:STR.edf 缺少序列号").doesNotContain("未识别", "\tat ")
    }

    @Test
    fun `默认导入写库并打印逐夜结果`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 2))

        val (exitCode, output) = execute(card, "--db", dbPath(), "--archive", archivePath())

        assertThat(exitCode).isZero()
        assertThat(output).contains("新夜 2")
        assertThat(output).contains("跳过 0")
        assertThat(output).contains("样本")
    }

    @Test
    fun `重复导入跳过全部夜`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 2))
        val args = arrayOf("--db", dbPath(), "--archive", archivePath())
        execute(card, *args)

        val (exitCode, output) = execute(card, *args)

        assertThat(exitCode).isZero()
        assertThat(output).contains("新夜 0")
        assertThat(output).contains("跳过 2")
    }

    @Test
    fun `full 强制重扫不产生重复数据`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 2))
        val args = arrayOf("--db", dbPath(), "--archive", archivePath())
        execute(card, *args)

        val (exitCode, output) = execute(card, "--full", *args)

        assertThat(exitCode).isZero()
        assertThat(output).contains("刷新 2")
        val second = execute(card, *args)
        assertThat(second.second).contains("跳过 2")
    }

    @Test
    fun `未指定卡且无配置默认卡时报错`() {
        val command = CommandLine(ImportCommand())
        val err = StringWriter()
        command.err = PrintWriter(err)
        val exitCode = command.execute("--db", dbPath())

        assertThat(exitCode).isNotZero()
        assertThat(err.toString()).contains("--card")
    }

    /* 输出的第二个非空行:头部行之后的第一个夜行 */
    private fun secondLineOf(output: String): String = output.lines().filter { it.isNotBlank() }[1]

    /* 输出的最后一个非空行:末尾的闲置行 */
    private fun lastLineOf(output: String): String = output.lines().filter { it.isNotBlank() }.last()

    /* 第一夜夜行的期望值:结构计数来自本类常量,数值一律经夹具期望值函数导出 */
    private fun expectedFirstNightLine(): String = "${S10SyntheticCard.sessionDateOf(0)}  文件 ${DATA_FILES_PER_NIGHT}" +
        "(PLD×${PLD_PER_NIGHT}/BRP×${BRP_PER_NIGHT}/SAD×${SAD_PER_NIGHT}/EVE×${EVE_PER_NIGHT}/CSL×${CSL_PER_NIGHT}" +
        ";空段 ${EMPTY_SEGMENTS_PER_NIGHT})" +
        "  使用 ${S10SyntheticCard.maskOnMinutes(0).roundToInt()} min  AHI ${S10SyntheticCard.ahi(0)}" +
        "  趋势 $TRENDS_PER_NIGHT 段  事件 $EVENTS_PER_NIGHT  未识别 0"

    private companion object {
        /* 每夜趋势序列:两段 PLD 各 9、两段 BRP 各 2、两段 SAD 各 2 */
        const val TRENDS_PER_NIGHT = 26

        /* 每夜事件:EVE 3 个加 CSL 1 个 */
        const val EVENTS_PER_NIGHT = 4

        /* 每夜数据文件条数(不含 STR 条目):PLD 3、BRP 2、SAD 2、EVE 2、CSL 2 */
        const val DATA_FILES_PER_NIGHT = 11

        const val PLD_PER_NIGHT = 3

        const val BRP_PER_NIGHT = 2

        const val SAD_PER_NIGHT = 2

        const val EVE_PER_NIGHT = 2

        const val CSL_PER_NIGHT = 2

        /* 每夜空段:只有文件头的零记录 PLD */
        const val EMPTY_SEGMENTS_PER_NIGHT = 1

        /* 每夜未识别:未识别信号在两段有记录的 PLD,未识别事件在第一段 EVE */
        const val UNKNOWN_PER_NIGHT = 3
    }
}
