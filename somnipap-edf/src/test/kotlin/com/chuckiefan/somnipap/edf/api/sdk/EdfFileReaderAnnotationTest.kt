package com.chuckiefan.somnipap.edf.api.sdk

import com.chuckiefan.somnipap.edf.testing.TestFixtures
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/** EDF+ 标注解析:起始时刻、时长(含空时长)与文本 */
class EdfFileReaderAnnotationTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `标注的起始时长与文本按 TAL 解析`() {
        val file = tempDir.resolve("plus.edf")
        TestFixtures.writeEdfPlus(file)

        EdfFileReader.open(file).use { reader ->
            /* 时间基准标注不属于业务标注,不进入列表 */
            assertThat(reader.annotations).hasSize(3)

            assertThat(reader.annotations[0].onsetSeconds).isEqualTo(2.0)
            assertThat(reader.annotations[0].durationSeconds).isEqualTo(20.0)
            assertThat(reader.annotations[0].text).isEqualTo("Apnea")

            assertThat(reader.annotations[1].onsetSeconds).isEqualTo(25.0)
            assertThat(reader.annotations[1].durationSeconds).isNull()
            assertThat(reader.annotations[1].text).isEqualTo("Snore")

            assertThat(reader.annotations[2].onsetSeconds).isEqualTo(95.5)
            assertThat(reader.annotations[2].durationSeconds).isEqualTo(3.0)
            assertThat(reader.annotations[2].text).isEqualTo("Arousal")
        }
    }

    @Test
    fun `普通 EDF 无标注`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)

        EdfFileReader.open(file).use { reader ->
            assertThat(reader.annotations).isEmpty()
        }
    }
}
