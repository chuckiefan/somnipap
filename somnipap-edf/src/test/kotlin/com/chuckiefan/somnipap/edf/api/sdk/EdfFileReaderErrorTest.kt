package com.chuckiefan.somnipap.edf.api.sdk

import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException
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
}
