package com.chuckiefan.somnipap.edf.api.sdk

import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException
import com.chuckiefan.somnipap.edf.testing.EdfFixtureWriter
import com.chuckiefan.somnipap.edf.testing.FixtureRecord
import com.chuckiefan.somnipap.edf.testing.FixtureSignal
import com.chuckiefan.somnipap.edf.testing.FixtureSpec
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.charset.Charset
import java.nio.file.Path
import java.time.LocalDateTime

/**
 * 非 ASCII 标签的底层库约束(阶段 2 实测):EDFlib 在打开时校验子头标签
 * 只含可打印 ASCII,含高位字节的标签字段整份文件被判为格式错误。
 * 若真机中文设备的标签确为非 ASCII 编码,需另行制定读取策略
 * (见 docs/resmed-s10-format.md 第 3.1 节待实测项)。
 */
class NonAsciiLabelConstraintTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `UTF-8 中文标签的文件被底层库拒收`() {
        assertThatThrownBy { openWith("漏气", Charsets.UTF_8) }
            .isInstanceOf(EdfReadException::class.java)
    }

    @Test
    fun `GBK 中文标签的文件被底层库拒收`() {
        assertThatThrownBy { openWith("漏气", Charset.forName("GBK")) }
            .isInstanceOf(EdfReadException::class.java)
    }

    @Test
    fun `ASCII 标签的文件正常打开`() {
        openWith("Leak", Charsets.US_ASCII).use { reader ->
            assertThat(reader.signals.single().label).isEqualTo("Leak")
        }
    }

    /* 写出单信号 EDF+,标签按指定编码落盘;写出后直接打开验证 */
    private fun openWith(
        label: String,
        charset: Charset,
    ): EdfFileReader {
        val file = tempDir.resolve("label_${charset.name()}.edf")
        val signal = FixtureSignal(label = label, unit = "L/min", samplesPerRecord = 1, labelCharset = charset)
        EdfFixtureWriter.write(
            FixtureSpec(
                path = file,
                patient = "PT-001 M 01-JAN-1980 Tester",
                recording = "Startdate 30-NOV-2026 ADMINCODE TECHNICIAN EQUIPMENT",
                reserved = "EDF+C",
                start = LocalDateTime.of(2026, 11, 30, 12, 0, 0),
                recordDurationSeconds = 1,
                signals = listOf(signal),
                records = listOf(FixtureRecord(samples = listOf(shortArrayOf(0.toShort())))),
            ),
        )
        return EdfFileReader.open(file)
    }
}
