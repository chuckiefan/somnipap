package com.chuckiefan.somnipap.edf.api.sdk

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import java.util.SortedMap
import java.util.TreeMap
import java.util.stream.Collectors

/**
 * 真实样本验证入口:对真实 EDF 样本(整张 SD 卡或其副本)逐一打开,汇总失败与形态统计。
 *
 * 样本不在版本库中。验证方式:
 *
 * ```
 * ./gradlew :somnipap-edf:test -Dsomnipap.edf.samples=<路径>
 * ```
 *
 * 路径可以是单个 .edf 文件,也可以是目录(递归收集全部 .edf),相对路径按仓库根目录解析。
 * 未提供该属性时本测试自动跳过;提供了路径但路径不存在或其中没有 .edf 文件时测试失败。
 * 单个文件失败不中止,全部打开后汇总报告。
 */
class RealSampleValidationTest {
    @Test
    fun `真实样本逐一打开并汇总结果`() {
        val samples = System.getProperty("somnipap.edf.samples")
        Assumptions.assumeTrue(samples != null, "未提供 -Dsomnipap.edf.samples,跳过真实样本验证")

        /* 显式给了路径却不存在,或其中没有 EDF 文件,都是使用上的错误,必须失败而不是当作跳过 */
        val root = Path.of(samples)
        check(Files.exists(root)) { "样本路径不存在:$root" }

        val files = collectEdfFiles(root)
        check(files.isNotEmpty()) { "样本路径中没有 .edf 文件:$root" }

        val stats = TreeMap<String, Int>()
        val zeroRecord = intArrayOf(0)
        val failures = ArrayList<String>()
        files.forEach { file ->
            runCatching { reportFile(file, stats, zeroRecord) }.onFailure { failures += "${file.fileName}: ${it.message}" }
        }
        println("真实样本验证:共 ${files.size} 个 EDF 文件,失败 ${failures.size} 个,零记录文件 ${zeroRecord[0]} 个")
        println("按文件类型:$stats")
        failures.forEach { println("  失败 $it") }
        assertThat(failures).isEmpty()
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

    /* 打开单个样本,做一致性校验并计入统计 */
    private fun reportFile(file: Path, stats: SortedMap<String, Int>, zeroRecord: IntArray) {
        EdfFileReader.open(file).use { reader ->
            assertSignalListValid(reader)
            val kind = file.fileName.toString().substringAfterLast('_').removeSuffix(".edf").uppercase()
            stats[kind] = (stats[kind] ?: 0) + 1
            if (reader.header.recordCount == 0L) {
                zeroRecord[0] += 1
            }
        }
    }

    /* 基本一致性:信号清单完整,每个信号有名称与有效采样定义 */
    private fun assertSignalListValid(reader: EdfFileReader) {
        check(reader.header.signalCount == reader.signals.size) {
            "signalCount 与信号清单长度不一致:${reader.header.signalCount} vs ${reader.signals.size}"
        }
        check(reader.signals.isNotEmpty()) { "信号清单为空" }
        check(reader.header.recordCount >= 0) { "记录数为负" }
        reader.signals.forEach { s ->
            check(s.label.isNotEmpty()) { "信号 ${s.index} 标签为空" }
            check(s.samplesPerRecord >= 0) { "信号 ${s.index}(${s.label})单记录采样数为负" }
            check(s.totalSamples >= 0) { "信号 ${s.index}(${s.label})总采样数为负" }
        }
    }
}
