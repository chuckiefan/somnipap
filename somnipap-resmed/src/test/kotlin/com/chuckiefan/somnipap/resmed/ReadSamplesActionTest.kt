package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.core.trend.TrendSeries
import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException
import com.chuckiefan.somnipap.edf.testing.EdfFixtureWriter
import com.chuckiefan.somnipap.edf.testing.FixtureRecord
import com.chuckiefan.somnipap.edf.testing.FixtureSignal
import com.chuckiefan.somnipap.edf.testing.FixtureSpec
import com.chuckiefan.somnipap.resmed.api.sdk.ResMedS10Adapter
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/**
 * 序列样本按需读取:适配器打开序列的来源文件,按通道定位信号、换算单位,
 * 缺失样本以 null 占位且其后样本位置不变;期望值一律经合成卡夹具的期望值函数。
 */
class ReadSamplesActionTest {
    @TempDir
    lateinit var tempDir: Path

    private val adapter = ResMedS10Adapter()

    @Test
    fun `PLD 通道样本按需读出并换算单位`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options())

        val leak = adapter.readSamples(card, pldSeries(TrendChannel.LEAK))
        assertThat(leak).hasSize(PLD_SAMPLE_COUNT.toInt())
        assertThat(leak[0]).isCloseTo(S10SyntheticCard.pldLeak(0), within(WITHIN))
        assertThat(leak[31]).isCloseTo(S10SyntheticCard.pldLeak(1), within(WITHIN))

        val therapy = adapter.readSamples(card, pldSeries(TrendChannel.THERAPY_PRESSURE))
        (0 until SAMPLES_PER_RECORD).forEach { k ->
            assertThat(therapy[RECORD_1_OFFSET + k]).isCloseTo(S10SyntheticCard.pldPressure(1, k), within(WITHIN))
        }
        assertThat(adapter.readSamples(card, pldSeries(TrendChannel.TIDAL_VOLUME))[0])
            .isCloseTo(S10SyntheticCard.pldTidalVolume(0), within(WITHIN))
        assertThat(adapter.readSamples(card, pldSeries(TrendChannel.FLOW_LIMITATION))[0])
            .isCloseTo(S10SyntheticCard.pldFlowLimitation(0), within(WITHIN))
    }

    @Test
    fun `样本缺失时用 null 占位且其后样本位置不变`() {
        val card = tempDir.resolve("card")
        writePldFixture(card.resolve(FIRST_PLD_PATH))

        val samples = adapter.readSamples(card, pldSeries(TrendChannel.THERAPY_PRESSURE))

        assertThat(samples).hasSize(PLD_SAMPLE_COUNT.toInt())
        assertThat(samples[MISSING_INDEX]).isNull()
        assertThat(samples[MISSING_INDEX - 1]).isCloseTo(S10SyntheticCard.pldPressure(0, MISSING_INDEX - 1), within(WITHIN))
        assertThat(samples[MISSING_INDEX + 1]).isCloseTo(S10SyntheticCard.pldPressure(0, MISSING_INDEX + 1), within(WITHIN))
    }

    @Test
    fun `SAD 的缺失样本读出 null`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options())

        val samples = adapter.readSamples(
            card,
            TrendSeries(TrendChannel.PULSE, SEGMENT_START, SAD_INTERVAL, SAD_SAMPLE_COUNT, SECOND_SAD_PATH),
        )

        assertThat(samples).hasSize(SAD_SAMPLE_COUNT.toInt())
        assertThat(samples).containsOnlyNulls()
    }

    @Test
    fun `序列对应的信号不存在时返回空列表`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options())

        /* PLD 文件里没有血氧信号:序列描述指向该文件时读出空列表 */
        assertThat(adapter.readSamples(card, pldSeries(TrendChannel.SPO2))).isEmpty()
    }

    @Test
    fun `文件打不开时原样抛出读取异常`() {
        val card = tempDir.resolve("card")

        assertThatThrownBy { adapter.readSamples(card, pldSeries(TrendChannel.LEAK)) }
            .isInstanceOf(EdfReadException::class.java)
    }

    /* PLD 序列描述:起点、间隔与样本数按夹具第一段形态 */
    private fun pldSeries(channel: TrendChannel): TrendSeries =
        TrendSeries(channel, SEGMENT_START, PLD_INTERVAL, PLD_SAMPLE_COUNT, FIRST_PLD_PATH)

    /* PLD 形态的夹具文件:治疗压力按夹具公式取值(记录 0 的缺失位补 −1),Crc16 恒为记录序号 */
    private fun writePldFixture(path: Path) {
        Files.createDirectories(path.toAbsolutePath().parent)
        val records = (0 until RECORD_COUNT).map { r -> FixtureRecord(listOf(pressSamples(r), shortArrayOf(r.toShort()))) }
        EdfFixtureWriter.write(
            FixtureSpec(
                path = path,
                patient = PATIENT_FIELD,
                recording = RECORDING_FIELD,
                reserved = null,
                start = SEGMENT_START,
                recordDurationSeconds = RECORD_DURATION_SECONDS,
                signals = pldFixtureSignals(),
                records = records,
            ),
        )
    }

    /* 夹具信号清单:治疗压力(物理 0..30 ↔ 数字 0..1500)加 Crc16,与合成卡的 PLD 一致 */
    private fun pldFixtureSignals(): List<FixtureSignal> = listOf(
        FixtureSignal(
            THERAPY_LABEL,
            unit = PRESSURE_UNIT,
            samplesPerRecord = SAMPLES_PER_RECORD,
            physicalMinimum = 0.0,
            physicalMaximum = 30.0,
            digitalMinimum = 0,
            digitalMaximum = 1500,
        ),
        FixtureSignal(
            CRC_LABEL,
            samplesPerRecord = 1,
            physicalMinimum = -32768.0,
            physicalMaximum = 32767.0,
            digitalMinimum = -32768,
            digitalMaximum = 32767,
        ),
    )

    /* 治疗压力单记录的数字值:按夹具公式,记录 0 的缺失位补 −1(越出数字下限,读出缺失) */
    private fun pressSamples(record: Int): ShortArray = ShortArray(SAMPLES_PER_RECORD) { k ->
        if (record == 0 && k == MISSING_INDEX) {
            MISSING_DIGITAL.toShort()
        } else {
            (PRESSURE_DIGITAL_BASE + PRESSURE_DIGITAL_STEP_PER_RECORD * record + k).toShort()
        }
    }

    private companion object {
        const val FIRST_PLD_PATH = "DATALOG/20261130/20261130_213005_PLD.edf"
        const val SECOND_SAD_PATH = "DATALOG/20261130/20261201_081500_SAD.edf"

        val SEGMENT_START = S10SyntheticCard.sessionDateOf(0).atTime(21, 30, 5)

        /* 第一段 PLD:每记录 30 × 3 条记录;SAD 每记录 60 × 1 条记录 */
        const val PLD_SAMPLE_COUNT = 90L
        const val SAD_SAMPLE_COUNT = 60L
        const val SAMPLES_PER_RECORD = 30
        const val RECORD_1_OFFSET = 30
        const val RECORD_COUNT = 3

        /* 记录 0 里补 −1 的缺失样本位 */
        const val MISSING_INDEX = 5
        const val WITHIN = 1e-9

        /* 间隔(秒) */
        const val PLD_INTERVAL = 2.0
        const val SAD_INTERVAL = 1.0

        /* PLD 形态夹具的信号标签、单位与文件头字段(与合成卡一致) */
        const val THERAPY_LABEL = "Press.2s"
        const val CRC_LABEL = "Crc16"
        const val PRESSURE_UNIT = "cmH2O"
        const val PATIENT_FIELD = "X X X X"
        const val RECORDING_FIELD = "Startdate"
        const val RECORD_DURATION_SECONDS = 60L

        /* 治疗压力的数字基值与每记录步进(物理 0..30 ↔ 数字 0..1500) */
        const val PRESSURE_DIGITAL_BASE = 500
        const val PRESSURE_DIGITAL_STEP_PER_RECORD = 50
        const val MISSING_DIGITAL = -1
    }
}
