package com.chuckiefan.somnipap.edf.api.sdk

import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import java.util.stream.Collectors

/**
 * 真实样本验证入口(阶段 1 验收项:对脱敏 STR/PLD/BRP 真实样本正确输出
 * 信号名、采样率、记录数)。
 *
 * 样本不在版本库中。验证方式:
 *
 * ```
 * ./gradlew :somnipap-edf:test -Dsomnipap.edf.samples=<路径>
 * ```
 *
 * 路径可以是单个 .edf 文件,也可以是目录(递归收集全部 .edf,如整张 SD 卡
 * 或其脱敏副本)。未提供该属性或目录中没有 .edf 文件时本测试自动跳过。
 */
class RealSampleValidationTest {
    @Test
    fun `真实样本逐一打开并输出信号清单`() {
        val samples = System.getProperty("somnipap.edf.samples")
        Assumptions.assumeTrue(samples != null, "未提供 -Dsomnipap.edf.samples,跳过真实样本验证")

        val root = Path.of(samples)
        Assumptions.assumeTrue(Files.exists(root), "样本路径不存在:$root")

        val files = collectEdfFiles(root)
        Assumptions.assumeTrue(files.isNotEmpty(), "样本目录中没有 .edf 文件:$root")

        println("真实样本验证:共 ${files.size} 个 EDF 文件")
        files.forEach { reportFile(it) }
    }

    /* 收集样本路径:单文件直接用,目录则递归收集全部 .edf 并排序 */
    private fun collectEdfFiles(root: Path): List<Path> {
        if (Files.isRegularFile(root)) {
            return listOf(root)
        }
        return Files.walk(root).use { stream ->
            stream
                .filter { Files.isRegularFile(it) }
                .filter {
                    it.fileName
                        .toString()
                        .lowercase()
                        .endsWith(".edf")
                }.sorted()
                .collect(Collectors.toList())
        }
    }

    /* 打开单个样本,打印头部摘要与信号清单并做基本一致性校验 */
    private fun reportFile(file: Path) {
        EdfFileReader.open(file).use { reader ->
            val h = reader.header
            println(
                "[${file.fileName}] ${h.fileType},${h.recordCount} 条记录 × ${h.recordDurationSeconds}s," +
                    "起始 ${h.startAt},${h.signalCount} 个信号,标注 ${reader.annotations.size} 条",
            )
            assertSignalListValid(reader)
            reader.signals.forEach { s ->
                println(
                    "  #${s.index} \"${s.label}\" ${s.sampleRateHz} Hz ${s.physicalUnit}," +
                        "${s.samplesPerRecord} 样本/记录,共 ${s.totalSamples} 样本",
                )
            }
        }
    }

    /* 基本一致性:信号清单完整,每个信号有名称与有效采样定义 */
    private fun assertSignalListValid(reader: EdfFileReader) {
        check(reader.header.signalCount == reader.signals.size) {
            "signalCount 与信号清单长度不一致:${reader.header.signalCount} vs ${reader.signals.size}"
        }
        check(reader.signals.isNotEmpty()) { "信号清单为空" }
        reader.signals.forEach { s ->
            check(s.label.isNotEmpty()) { "信号 ${s.index} 标签为空" }
            check(s.samplesPerRecord >= 0) { "信号 ${s.index}(${s.label})单记录采样数为负" }
            check(s.totalSamples >= 0) { "信号 ${s.index}(${s.label})总采样数为负" }
        }
    }
}
