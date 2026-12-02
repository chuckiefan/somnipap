package com.chuckiefan.somnipap.edf.api.sdk

import com.chuckiefan.somnipap.edf.api.model.EdfFileType
import com.chuckiefan.somnipap.edf.api.model.EdfStartDateTime
import com.chuckiefan.somnipap.edf.testing.TestFixtures
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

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
            assertThat(h.gender).isEqualTo("Male")
            /* 库把出生日期转写为小写月份缩写 */
            assertThat(h.birthDate).isEqualTo("01 jan 1980")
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
}
