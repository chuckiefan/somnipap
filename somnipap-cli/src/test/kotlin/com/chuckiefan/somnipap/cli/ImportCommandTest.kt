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
    fun `dry-run 打印设备与每夜清单`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 2))

        val (exitCode, output) = execute(card, "--dry-run")

        assertThat(exitCode).isZero()
        assertThat(output).contains("ResMed", S10SyntheticCard.SERIAL)
        assertThat(output).contains("2026-11-30")
        assertThat(output).contains("2026-12-01")
        assertThat(output).contains("AHI 4.5")
        assertThat(output).contains("未识别标签 0")
    }

    @Test
    fun `未识别标签逐条列出`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(
            card,
            S10SyntheticCard.Options(nights = 1, unknownSignalLabel = "Mystery Signal"),
        )

        val (exitCode, output) = execute(card, "--dry-run")

        assertThat(exitCode).isZero()
        assertThat(output).contains("Mystery Signal")
        assertThat(output).contains("未识别标签 1")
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
}
