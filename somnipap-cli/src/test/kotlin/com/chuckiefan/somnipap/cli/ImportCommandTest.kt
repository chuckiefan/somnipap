package com.chuckiefan.somnipap.cli

import com.chuckiefan.somnipap.cli.api.cli.ImportCommand
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import picocli.CommandLine
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.file.Path

/** import 命令:dry-run 打印每夜解析清单 */
class ImportCommandTest {
    @TempDir
    lateinit var tempDir: Path

    private fun execute(
        card: Path,
        vararg args: String,
    ): Pair<Int, String> {
        val command = CommandLine(ImportCommand())
        val out = StringWriter()
        val err = StringWriter()
        command.out = PrintWriter(out)
        command.err = PrintWriter(err)
        val exitCode = command.execute("--card", card.toString(), *args)
        return exitCode to (out.toString() + err.toString())
    }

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
    fun `缺少 dry-run 时提示阶段 2 仅支持解析清单`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1))

        val (exitCode, output) = execute(card)

        assertThat(exitCode).isNotZero()
        assertThat(output).contains("--dry-run")
    }
}
