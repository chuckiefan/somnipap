package com.chuckiefan.somnipap.edf.api.sdk

import com.chuckiefan.somnipap.edf.api.model.EdfFileType
import com.chuckiefan.somnipap.edf.api.model.EdfStartDateTime
import com.chuckiefan.somnipap.edf.testing.EdfFixtureWriter
import com.chuckiefan.somnipap.edf.testing.FixtureRecord
import com.chuckiefan.somnipap.edf.testing.FixtureSignal
import com.chuckiefan.somnipap.edf.testing.FixtureSpec
import com.chuckiefan.somnipap.edf.testing.TestFixtures
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDateTime

/** 文件头解析:普通 EDF 与 EDF+ 两种形态的字段取值 */
class EdfFileReaderHeaderTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `普通 EDF 头部字段按原文返回`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)

        EdfFileReader.open(file).use { reader ->
            val h = reader.header
            assertThat(h.fileType).isEqualTo(EdfFileType.EDF)
            assertThat(h.patient).isEqualTo("FIXTURE PATIENT")
            assertThat(h.recording).isEqualTo("FIXTURE RECORDING")
            /* EDF+ 子字段在普通 EDF 中全部为空 */
            assertThat(h.patientCode).isEmpty()
            assertThat(h.gender).isEmpty()
            assertThat(h.birthDate).isEmpty()
            assertThat(h.patientName).isEmpty()
            assertThat(h.patientAdditional).isEmpty()
            assertThat(h.administrationCode).isEmpty()
            assertThat(h.technician).isEmpty()
            assertThat(h.equipment).isEmpty()
            assertThat(h.recordingAdditional).isEmpty()
            assertThat(h.reserved).isEmpty()
            assertThat(h.startAt).isEqualTo(EdfStartDateTime(2026, 11, 30, 12, 0, 0, 0))
            assertThat(h.recordCount).isEqualTo(5)
            assertThat(h.recordDurationSeconds).isEqualTo(1.0)
            assertThat(h.signalCount).isEqualTo(2)
            assertThat(h.durationSeconds).isEqualTo(5.0)
        }
    }

    @Test
    fun `EDF+ 头部拆出子字段且原始字段为空`() {
        val file = tempDir.resolve("plus.edf")
        TestFixtures.writeEdfPlus(file)

        EdfFileReader.open(file).use { reader ->
            val h = reader.header
            assertThat(h.fileType).isEqualTo(EdfFileType.EDF_PLUS)
            /* EDF+ 按规范把患者/录制原文拆为子字段,原文字段为空串 */
            assertThat(h.patient).isEmpty()
            assertThat(h.recording).isEmpty()
            assertThat(h.patientCode).isEqualTo("PT-001")
            assertThat(h.gender).isEqualTo("M")
            /* 子字段按原文返回,不改写日期与性别 */
            assertThat(h.birthDate).isEqualTo("01-JAN-1980")
            assertThat(h.patientName).isEqualTo("Tester")
            assertThat(h.administrationCode).isEqualTo("ADMINCODE")
            assertThat(h.technician).isEqualTo("TECHNICIAN")
            assertThat(h.equipment).isEqualTo("EQUIPMENT")
            assertThat(h.recordingAdditional).isEqualTo("SRN=123456")
            assertThat(h.reserved).isEqualTo("EDF+C")
            assertThat(h.recordCount).isEqualTo(10)
            assertThat(h.recordDurationSeconds).isEqualTo(1.0)
            /* 数据信号 1 个,标注通道不计入 */
            assertThat(h.signalCount).isEqualTo(1)
            assertThat(h.durationSeconds).isEqualTo(10.0)
        }
    }

    @Test
    fun `数据类不可变且相等性按值比较`() {
        val a = EdfStartDateTime(2026, 1, 1, 0, 0, 0, 0)
        val b = EdfStartDateTime(2026, 1, 1, 0, 0, 0, 0)
        assertThat(a).isEqualTo(b)
        assertThat(a.hashCode()).isEqualTo(b.hashCode())
    }

    @Test
    fun `EDF+ 的占位与附加信息按原文拆分`() {
        val file = tempDir.resolve("placeholders.edf")
        writePlaceholderEdfPlus(file)

        EdfFileReader.open(file).use { reader ->
            val h = reader.header
            assertThat(h.patient).isEmpty()
            assertThat(h.recording).isEmpty()
            assertThat(h.patientCode).isEqualTo("X")
            assertThat(h.gender).isEqualTo("X")
            assertThat(h.birthDate).isEqualTo("X")
            /* 姓名槽是占位 X,其后的两段都归附加信息 */
            assertThat(h.patientName).isEqualTo("X")
            assertThat(h.patientAdditional).isEqualTo("AB31 3DB1")
            assertThat(h.administrationCode).isEqualTo("X")
            assertThat(h.technician).isEqualTo("X")
            assertThat(h.equipment).isEqualTo("X")
            /* 附加信息里的连续空白压成单个空格 */
            assertThat(h.recordingAdditional).isEqualTo("SRN=123456 MID=36 VID=26")
            assertThat(h.startAt).isEqualTo(EdfStartDateTime(2025, 12, 23, 12, 0, 0, 0))
        }
    }

    @Test
    fun `EDF+ 录制字段不以 Startdate 开头时不拆分`() {
        val file = tempDir.resolve("plain-recording.edf")
        EdfFixtureWriter.write(
            FixtureSpec(
                path = file,
                patient = "PT-001 M 01-JAN-1980 Tester",
                recording = "FIXTURE RECORDING",
                reserved = "EDF+C",
                start = TestFixtures.START,
                recordDurationSeconds = 1,
                signals = listOf(FixtureSignal(label = "Spo2", unit = "%", samplesPerRecord = 1)),
                records = listOf(FixtureRecord(samples = listOf(shortArrayOf(90)))),
            ),
        )

        EdfFileReader.open(file).use { reader ->
            val h = reader.header
            assertThat(h.fileType).isEqualTo(EdfFileType.EDF_PLUS)
            /* 患者字段照常拆分;录制字段保持原文,各子字段为空 */
            assertThat(h.patientCode).isEqualTo("PT-001")
            assertThat(h.recording).isEqualTo("FIXTURE RECORDING")
            assertThat(h.administrationCode).isEmpty()
            assertThat(h.technician).isEmpty()
            assertThat(h.equipment).isEmpty()
            assertThat(h.recordingAdditional).isEmpty()
        }
    }

    /* 患者字段以占位开头、录制字段带附加信息的 EDF+D 文件 */
    private fun writePlaceholderEdfPlus(file: Path) {
        EdfFixtureWriter.write(
            FixtureSpec(
                path = file,
                patient = "X X X X AB31 3DB1",
                recording = "Startdate 23-DEC-2025 X X X SRN=123456  MID=36  VID=26",
                reserved = "EDF+D",
                start = LocalDateTime.of(2025, 12, 23, 12, 0, 0),
                recordDurationSeconds = 0,
                signals = listOf(TestFixtures.crc16Signal()),
                records = listOf(FixtureRecord(samples = listOf(shortArrayOf(7)))),
            ),
        )
    }

    @Test
    fun `记录数为五位数时按 8 字节字段完整读出`() {
        val file = tempDir.resolve("many-records.edf")
        EdfFixtureWriter.write(
            FixtureSpec(
                path = file,
                patient = "FIXTURE PATIENT",
                recording = "FIXTURE RECORDING",
                reserved = null,
                start = TestFixtures.START,
                recordDurationSeconds = 1,
                signals = listOf(FixtureSignal(label = "Flow", unit = "L/s", samplesPerRecord = 1)),
                records = List(MANY_RECORDS) { FixtureRecord(samples = listOf(shortArrayOf(1))) },
            ),
        )

        EdfFileReader.open(file).use { reader ->
            assertThat(reader.header.recordCount).isEqualTo(MANY_RECORDS.toLong())
            assertThat(reader.signals.single().totalSamples).isEqualTo(MANY_RECORDS.toLong())
        }
    }

    private companion object {
        /* 超过四位的记录数,用来锁定记录数字段按 8 字节读取 */
        const val MANY_RECORDS = 10000
    }
}
