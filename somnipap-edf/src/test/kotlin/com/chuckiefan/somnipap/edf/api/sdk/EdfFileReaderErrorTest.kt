package com.chuckiefan.somnipap.edf.api.sdk

import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException
import com.chuckiefan.somnipap.edf.testing.EdfFixtureWriter
import com.chuckiefan.somnipap.edf.testing.FixtureRecord
import com.chuckiefan.somnipap.edf.testing.FixtureSignal
import com.chuckiefan.somnipap.edf.testing.FixtureSpec
import com.chuckiefan.somnipap.edf.testing.TestFixtures
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/** 错误路径:文件缺失、格式错误、参数越界、标注通道读取与关闭后使用 */
class EdfFileReaderErrorTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `打开不存在的文件抛出 EdfReadException`() {
        val missing = tempDir.resolve("missing.edf")
        assertThatThrownBy { EdfFileReader.open(missing) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("打开失败")
    }

    @Test
    fun `打开非 EDF 内容抛出 EdfReadException`() {
        val garbage = tempDir.resolve("garbage.edf")
        Files.write(garbage, ByteArray(512) { 'x'.code.toByte() })
        assertThatThrownBy { EdfFileReader.open(garbage) }
            .isInstanceOf(EdfReadException::class.java)
    }

    @Test
    fun `打开头部截断的文件抛出 EdfReadException`() {
        val truncated = tempDir.resolve("truncated.edf")
        Files.write(truncated, ByteArray(100) { 'A'.code.toByte() })
        assertThatThrownBy { EdfFileReader.open(truncated) }
            .isInstanceOf(EdfReadException::class.java)
    }

    @Test
    fun `信号序号越界抛出 IllegalArgumentException`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)

        EdfFileReader.open(file).use { reader ->
            assertThatThrownBy { reader.readRecord(-1, 0) }.isInstanceOf(IllegalArgumentException::class.java)
            assertThatThrownBy { reader.readRecord(2, 0) }.isInstanceOf(IllegalArgumentException::class.java)
            assertThatThrownBy { reader.readSamples(2, 0, 1) }.isInstanceOf(IllegalArgumentException::class.java)
            assertThatThrownBy { reader.samples(5).firstOrNull() }.isInstanceOf(IllegalArgumentException::class.java)
        }
    }

    @Test
    fun `记录序号越界抛出 IllegalArgumentException`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)

        EdfFileReader.open(file).use { reader ->
            assertThatThrownBy { reader.readRecord(0, -1) }.isInstanceOf(IllegalArgumentException::class.java)
            assertThatThrownBy { reader.readRecord(0, 5) }.isInstanceOf(IllegalArgumentException::class.java)
        }
    }

    @Test
    fun `窗口读取越界抛出 IllegalArgumentException`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)

        EdfFileReader.open(file).use { reader ->
            assertThatThrownBy { reader.readSamples(0, -1, 1) }.isInstanceOf(IllegalArgumentException::class.java)
            assertThatThrownBy { reader.readSamples(0, 20, 1) }.isInstanceOf(IllegalArgumentException::class.java)
            assertThatThrownBy { reader.readSamples(0, 16, 5) }.isInstanceOf(IllegalArgumentException::class.java)
            assertThatThrownBy { reader.readSamples(0, 0, -1) }.isInstanceOf(IllegalArgumentException::class.java)
        }
    }

    @Test
    fun `EDF+ 文件中标注通道不可作为信号读取`() {
        val file = tempDir.resolve("plus.edf")
        TestFixtures.writeEdfPlus(file)

        EdfFileReader.open(file).use { reader ->
            /* 标注通道不在信号清单中,按数据信号序号访问即为越界 */
            assertThatThrownBy { reader.readRecord(1, 0) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("越界")
            assertThatThrownBy { reader.readSamples(1, 0, 1) }
                .isInstanceOf(IllegalArgumentException::class.java)
        }
    }

    @Test
    fun `关闭后禁止读取且重复关闭无副作用`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)

        val reader = EdfFileReader.open(file)
        reader.close()
        assertThatThrownBy { reader.readRecord(0, 0) }.isInstanceOf(IllegalStateException::class.java)
        assertThatThrownBy { reader.readSamples(0, 0, 1) }.isInstanceOf(IllegalStateException::class.java)
        assertThatThrownBy { reader.samples(0).firstOrNull() }.isInstanceOf(IllegalStateException::class.java)
        reader.close()
    }

    @Test
    fun `打开数据区截断的文件抛出 EdfReadException`() {
        val file = tempDir.resolve("cut.edf")
        TestFixtures.writePlainEdf(file)
        Files.write(file, Files.readAllBytes(file).copyOf(800))

        assertThatThrownBy { EdfFileReader.open(file) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("数据区截断")
    }

    /* 以下为补齐的拒绝路径断言:先用夹具写出合法文件,再原地改字节后重新打开 */

    @Test
    fun `头部大小与信号数不符时拒收`() {
        val file = tempDir.resolve("single.edf")
        writeSingleSignalEdf(file)
        patched(file, 184, "768     ")

        assertThatThrownBy { EdfFileReader.open(file) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("头部大小 768 与信号数 1 不符")
    }

    @Test
    fun `信号子头截断时拒收`() {
        val file = tempDir.resolve("single.edf")
        writeSingleSignalEdf(file)
        Files.write(file, Files.readAllBytes(file).copyOf(256 + 100))

        assertThatThrownBy { EdfFileReader.open(file) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("文件头截断,不足 512 字节")
    }

    @Test
    fun `EDF+ 缺少标注通道时拒收`() {
        val file = tempDir.resolve("plus.edf")
        TestFixtures.writeEdfPlus(file)
        /* 标注通道是信号 1:标签字段之前没有更早的字段,偏移 = 256 + 16×1 */
        patched(file, 256 + 16 * 1, "XDF Annotations ")

        assertThatThrownBy { EdfFileReader.open(file) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("EDF+ 文件缺少标注通道")
    }

    @Test
    fun `记录时长为负时拒收`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)
        patched(file, 244, "-1.00   ")

        assertThatThrownBy { EdfFileReader.open(file) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("记录时长为负")
    }

    @Test
    fun `记录数为 -1 以外的负数时拒收`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)
        patched(file, 236, "-2      ")

        assertThatThrownBy { EdfFileReader.open(file) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("记录数为负")
    }

    @Test
    fun `数字量程上下限相同时拒收`() {
        val file = tempDir.resolve("single.edf")
        writeSingleSignalEdf(file)
        patched(file, 256 + 128 * 1 + 8 * 0, "-2048   ")

        assertThatThrownBy { EdfFileReader.open(file) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("量程或采样数不合式")
    }

    @Test
    fun `每记录采样数为负时拒收`() {
        val file = tempDir.resolve("single.edf")
        writeSingleSignalEdf(file)
        patched(file, 256 + 216 * 1 + 8 * 0, "-1      ")

        assertThatThrownBy { EdfFileReader.open(file) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("量程或采样数不合式")
    }

    @Test
    fun `记录时长不是有限数字时拒收`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)
        patched(file, 244, "NaN     ")

        assertThatThrownBy { EdfFileReader.open(file) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("记录时长不是有限数字")
    }

    @Test
    fun `信号的物理量程不是有限数字时拒收`() {
        val file = tempDir.resolve("single.edf")
        writeSingleSignalEdf(file)
        /* 物理量程上限是第 5 个字段组:偏移 = 256 + (16 + 80 + 8 + 8)×1 */
        patched(file, 256 + 112 * 1, "Infinity ")

        assertThatThrownBy { EdfFileReader.open(file) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("信号的物理量程上限 不是有限数字")
    }

    @Test
    fun `有数据记录但单条记录没有字节时拒收`() {
        val file = tempDir.resolve("empty-records.edf")
        EdfFixtureWriter.write(
            FixtureSpec(
                path = file,
                patient = "FIXTURE PATIENT",
                recording = "FIXTURE RECORDING",
                reserved = null,
                start = TestFixtures.START,
                recordDurationSeconds = 1,
                signals = listOf(FixtureSignal(label = "Flow", unit = "L/s", samplesPerRecord = 0)),
                records = List(5) { FixtureRecord(samples = listOf(ShortArray(0))) },
            ),
        )

        assertThatThrownBy { EdfFileReader.open(file) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("单条数据记录没有字节")
    }

    /** 把 text 的 US-ASCII 字节原地写进文件从 offset 起的位置 */
    private fun patched(file: Path, offset: Int, text: String) {
        val bytes = Files.readAllBytes(file)
        text.toByteArray(Charsets.US_ASCII).copyInto(bytes, offset)
        Files.write(file, bytes)
    }

    /** 单数据信号的普通 EDF:头部 512 字节,量程为默认 -2048..2047,5 条记录 × 1 秒 */
    private fun writeSingleSignalEdf(path: Path) {
        val records =
            (0 until 5).map { r -> FixtureRecord(samples = listOf(shortArrayOf((r * 2).toShort(), (r * 2 + 1).toShort()))) }
        EdfFixtureWriter.write(
            FixtureSpec(
                path = path,
                patient = "FIXTURE PATIENT",
                recording = "FIXTURE RECORDING",
                reserved = null,
                start = TestFixtures.START,
                recordDurationSeconds = 1,
                signals = listOf(FixtureSignal(label = "Flow", unit = "L/s", samplesPerRecord = 2)),
                records = records,
            ),
        )
    }
}
