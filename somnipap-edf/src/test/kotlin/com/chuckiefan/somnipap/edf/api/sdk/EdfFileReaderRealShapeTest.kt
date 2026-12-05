package com.chuckiefan.somnipap.edf.api.sdk

import com.chuckiefan.somnipap.edf.api.model.EdfFileType
import com.chuckiefan.somnipap.edf.testing.EdfFixtureWriter
import com.chuckiefan.somnipap.edf.testing.FixtureAnnotation
import com.chuckiefan.somnipap.edf.testing.FixtureRecord
import com.chuckiefan.somnipap.edf.testing.FixtureSignal
import com.chuckiefan.somnipap.edf.testing.FixtureSpec
import com.chuckiefan.somnipap.edf.testing.TestFixtures
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDateTime

/** 按 S10 真实文件的形态读取:零记录文件、EDF+D 零时长且标注通道在首位并带数据信号 */
class EdfFileReaderRealShapeTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `记录数为 -1 的零记录文件按零记录打开`() {
        val file = tempDir.resolve("stub.edf")
        EdfFixtureWriter.write(
            FixtureSpec(
                path = file,
                patient = "X X X X AB31 3DB1",
                recording = "Startdate 23-DEC-2025 X X X SRN=123456",
                reserved = "EDF",
                start = START,
                recordDurationSeconds = 60,
                signals = listOf(FixtureSignal(label = "Press.2s", unit = "cmH2O", samplesPerRecord = 30)),
                records = emptyList(),
                headerOnly = true,
            ),
        )

        EdfFileReader.open(file).use { reader ->
            assertThat(reader.header.fileType).isEqualTo(EdfFileType.EDF)
            assertThat(reader.header.reserved).isEqualTo("EDF")
            assertThat(reader.header.recordCount).isEqualTo(0)
            assertThat(reader.signals.single().totalSamples).isEqualTo(0)
            assertThat(reader.signals.single().sampleRateHz).isEqualTo(0.5)
            assertThat(reader.samples(0).toList()).isEmpty()
            assertThat(reader.readSamples(0, 0, 0)).isEmpty()
        }
    }

    @Test
    fun `EDF+D 零时长且标注通道在首位并带数据信号时正常读取`() {
        val file = tempDir.resolve("eve.edf")
        writeAnnotationFirstDiscontinuousEdf(file)

        EdfFileReader.open(file).use { reader ->
            assertThat(reader.header.fileType).isEqualTo(EdfFileType.EDF_PLUS)
            assertThat(reader.header.recordDurationSeconds).isEqualTo(0.0)
            assertThat(reader.signals.single().label).isEqualTo("Crc16")
            assertThat(reader.signals.single().sampleRateHz).isEqualTo(0.0)
            assertThat(reader.readRecord(0, 0)).containsExactly(1.0)
            assertThat(reader.readRecord(0, 1)).containsExactly(1234.0)

            /* 时间基准标注不进入清单 */
            assertThat(reader.annotations).hasSize(2)
            assertThat(reader.annotations[0].text).isEqualTo("Recording starts")
            assertThat(reader.annotations[0].onsetSeconds).isEqualTo(0.0)
            assertThat(reader.annotations[0].durationSeconds).isEqualTo(0.0)
            assertThat(reader.annotations[1].text).isEqualTo("Hypopnea")
            assertThat(reader.annotations[1].onsetSeconds).isEqualTo(1234.5)
            assertThat(reader.annotations[1].durationSeconds).isEqualTo(10.0)
        }
    }

    /* 标注通道在首位、记录时长为 0 的 EDF+D 文件:每条记录带一个 Crc16 样本与一条标注 */
    private fun writeAnnotationFirstDiscontinuousEdf(file: Path) {
        EdfFixtureWriter.write(
            FixtureSpec(
                path = file,
                patient = "X X X X AB31 3DB1",
                recording = "Startdate 23-DEC-2025 X X X SRN=123456",
                reserved = "EDF+D",
                start = START,
                recordDurationSeconds = 0,
                signals = listOf(TestFixtures.crc16Signal()),
                records =
                listOf(
                    FixtureRecord(
                        samples = listOf(shortArrayOf(1)),
                        annotations = listOf(FixtureAnnotation(onsetSeconds = 0.0, durationSeconds = 0.0, text = "Recording starts")),
                    ),
                    FixtureRecord(
                        samples = listOf(shortArrayOf(1234)),
                        annotations = listOf(FixtureAnnotation(onsetSeconds = 1234.5, durationSeconds = 10.0, text = "Hypopnea")),
                    ),
                ),
                annotationFirst = true,
            ),
        )
    }

    private companion object {
        val START: LocalDateTime = LocalDateTime.of(2025, 12, 23, 12, 0, 0)
    }
}
