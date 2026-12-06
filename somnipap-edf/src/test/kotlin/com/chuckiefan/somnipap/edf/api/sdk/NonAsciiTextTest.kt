package com.chuckiefan.somnipap.edf.api.sdk

import com.chuckiefan.somnipap.edf.testing.EdfFixtureWriter
import com.chuckiefan.somnipap.edf.testing.FixtureRecord
import com.chuckiefan.somnipap.edf.testing.FixtureSignal
import com.chuckiefan.somnipap.edf.testing.FixtureSpec
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.charset.Charset
import java.nio.file.Path
import java.time.LocalDateTime

/**
 * 非 ASCII 头部文本的读取:头部按 UTF-8 解码,不要求可打印 ASCII。
 * 真实 S10 卡的 STR.edf 有三个信号的单位是 UTF-8 的 °C;非 UTF-8 的字节按替换字符读出,不拒收整份文件。
 */
class NonAsciiTextTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `UTF-8 中文标签可读`() {
        openWith("漏气", Charsets.UTF_8, "L/min").use { reader ->
            assertThat(reader.signals.single().label).isEqualTo("漏气")
        }
    }

    @Test
    fun `非 UTF-8 的标签按替换字符读出而不拒收`() {
        openWith("漏气", Charset.forName("GBK"), "L/min").use { reader ->
            assertThat(reader.signals.single().label).contains("\uFFFD")
        }
    }

    @Test
    fun `UTF-8 的摄氏度单位可读`() {
        openWith("S.Temp", Charsets.UTF_8, "°C").use { reader ->
            assertThat(reader.signals.single().physicalUnit).isEqualTo("°C")
        }
    }

    @Test
    fun `ASCII 标签正常读取`() {
        openWith("Leak", Charsets.US_ASCII, "L/min").use { reader ->
            assertThat(reader.signals.single().label).isEqualTo("Leak")
        }
    }

    /* 写出单信号 EDF+,标签与单位按指定编码落盘;写出后直接打开 */
    private fun openWith(label: String, charset: Charset, unit: String): EdfFileReader {
        val file = tempDir.resolve("label_${charset.name()}.edf")
        val signal = FixtureSignal(label = label, labelCharset = charset, unit = unit, unitCharset = charset, samplesPerRecord = 1)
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
