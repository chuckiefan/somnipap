package com.chuckiefan.somnipap.edf.api.sdk

import com.chuckiefan.somnipap.edf.testing.TestFixtures
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/** 信号枚举:信号清单、子头字段与采样率计算 */
class EdfFileReaderSignalTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `枚举全部信号及其子头字段`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)

        EdfFileReader.open(file).use { reader ->
            assertThat(reader.signals).hasSize(2)

            val flow = reader.signals[0]
            assertThat(flow.index).isEqualTo(0)
            assertThat(flow.label).isEqualTo("Flow")
            assertThat(flow.physicalUnit).isEqualTo("L/s")
            assertThat(flow.physicalMinimum).isEqualTo(-2048.0)
            assertThat(flow.physicalMaximum).isEqualTo(2047.0)
            assertThat(flow.digitalMinimum).isEqualTo(-2048)
            assertThat(flow.digitalMaximum).isEqualTo(2047)
            assertThat(flow.samplesPerRecord).isEqualTo(4)
            assertThat(flow.totalSamples).isEqualTo(20)
            assertThat(flow.sampleRateHz).isEqualTo(4.0)

            val pressure = reader.signals[1]
            assertThat(pressure.index).isEqualTo(1)
            assertThat(pressure.label).isEqualTo("Pressure")
            assertThat(pressure.physicalUnit).isEqualTo("cmH2O")
            assertThat(pressure.samplesPerRecord).isEqualTo(2)
            assertThat(pressure.totalSamples).isEqualTo(10)
            assertThat(pressure.sampleRateHz).isEqualTo(2.0)
        }
    }

    @Test
    fun `非默认物理量程与预滤波字段正确返回`() {
        val file = tempDir.resolve("scale.edf")
        TestFixtures.writeScalingEdf(file)

        EdfFileReader.open(file).use { reader ->
            val signal = reader.signals.single()
            assertThat(signal.physicalMinimum).isEqualTo(-10.0)
            assertThat(signal.physicalMaximum).isEqualTo(10.0)
            assertThat(signal.digitalMinimum).isEqualTo(-100)
            assertThat(signal.digitalMaximum).isEqualTo(100)
            assertThat(signal.transducer).isEqualTo("thermistor")
            assertThat(signal.preFiltering).isEqualTo("HP:0.1Hz")
        }
    }

    @Test
    fun `EDF+ 文件的信号清单只含数据信号`() {
        val file = tempDir.resolve("plus.edf")
        TestFixtures.writeEdfPlus(file)

        EdfFileReader.open(file).use { reader ->
            /* 标注通道不属于数据信号,不进入清单,标注统一走 annotations */
            assertThat(reader.header.signalCount).isEqualTo(1)
            assertThat(reader.signals).hasSize(1)
            assertThat(reader.signals[0].label).isEqualTo("Spo2")
        }
    }
}
