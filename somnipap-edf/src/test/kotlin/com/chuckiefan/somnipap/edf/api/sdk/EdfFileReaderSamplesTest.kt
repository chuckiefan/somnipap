package com.chuckiefan.somnipap.edf.api.sdk

import com.chuckiefan.somnipap.edf.testing.TestFixtures
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/** 样本读取:逐记录、窗口、整信号序列、交错读取与物理量程换算 */
class EdfFileReaderSamplesTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `逐记录读取与期望值一致且可重复读取`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)

        EdfFileReader.open(file).use { reader ->
            for (r in 0 until TestFixtures.RECORDS) {
                val expectedFlow = TestFixtures.flowSamples(r).map { it.toDouble() }.toDoubleArray()
                val expectedPressure = TestFixtures.pressureSamples(r).map { it.toDouble() }.toDoubleArray()
                /* 同一记录读两次,结果一致(每次读取独立定位) */
                assertThat(reader.readRecord(0, r.toLong())).containsExactly(*expectedFlow)
                assertThat(reader.readRecord(0, r.toLong())).containsExactly(*expectedFlow)
                assertThat(reader.readRecord(1, r.toLong())).containsExactly(*expectedPressure)
            }
        }
    }

    @Test
    fun `多信号交错读取互不干扰`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)

        EdfFileReader.open(file).use { reader ->
            for (r in 0 until TestFixtures.RECORDS) {
                assertThat(reader.readRecord(0, r.toLong()))
                    .containsExactly(*TestFixtures.flowSamples(r).map { it.toDouble() }.toDoubleArray())
                assertThat(reader.readRecord(1, r.toLong()))
                    .containsExactly(*TestFixtures.pressureSamples(r).map { it.toDouble() }.toDoubleArray())
                assertThat(reader.readRecord(0, r.toLong()))
                    .containsExactly(*TestFixtures.flowSamples(r).map { it.toDouble() }.toDoubleArray())
            }
        }
    }

    @Test
    fun `窗口读取返回指定区间样本`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)

        EdfFileReader.open(file).use { reader ->
            val all = TestFixtures.flowAll()
            assertThat(reader.readSamples(0, 0, 4)).containsExactly(*all.subList(0, 4).toDoubleArray())
            assertThat(reader.readSamples(0, 3, 5)).containsExactly(*all.subList(3, 8).toDoubleArray())
            assertThat(reader.readSamples(0, 19, 1)).containsExactly(*all.subList(19, 20).toDoubleArray())
            assertThat(reader.readSamples(0, 0, 0)).isEmpty()
        }
    }

    @Test
    fun `整信号惰性序列与期望值一致且可重复消费`() {
        val file = tempDir.resolve("plain.edf")
        TestFixtures.writePlainEdf(file)

        EdfFileReader.open(file).use { reader ->
            val expected = TestFixtures.flowAll()
            assertThat(reader.samples(0).toList()).isEqualTo(expected)
            assertThat(reader.samples(0).toList()).isEqualTo(expected)
            assertThat(reader.samples(1).toList()).hasSize(10)
        }
    }

    @Test
    fun `物理量程按子头定义换算`() {
        val file = tempDir.resolve("scale.edf")
        TestFixtures.writeScalingEdf(file)

        EdfFileReader.open(file).use { reader ->
            /* 数字值 -100/0/100 → 物理值 -10/0/10(浮点换算,按精度断言) */
            val values = reader.samples(0).toList()
            assertThat(values).hasSize(3)
            assertThat(values[0]).isCloseTo(-10.0, within(1e-9))
            assertThat(values[1]).isCloseTo(0.0, within(1e-9))
            assertThat(values[2]).isCloseTo(10.0, within(1e-9))
        }
    }

    @Test
    fun `数字值越出量程的样本读出 NaN`() {
        val file = tempDir.resolve("range.edf")
        TestFixtures.writeRangingEdf(file)

        EdfFileReader.open(file).use { reader ->
            val values = reader.samples(0).toList()
            assertThat(values).hasSize(4)
            assertThat(values[0]).isNaN()
            assertThat(values[1]).isCloseTo(0.0, within(1e-9))
            assertThat(values[2]).isCloseTo(1.0, within(1e-9))
            assertThat(values[3]).isNaN()
        }
    }
}
