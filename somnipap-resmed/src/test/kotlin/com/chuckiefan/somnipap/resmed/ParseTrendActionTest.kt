package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import com.chuckiefan.somnipap.resmed.biz.action.ParseTrendAction
import com.chuckiefan.somnipap.resmed.biz.bo.TrendResultBo
import com.chuckiefan.somnipap.resmed.biz.param.ParseInputParam
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDateTime

/** 趋势文件(PLD/BRP/SAD)解析:信号映射到通道、单位换算与未识别报告 */
class ParseTrendActionTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `PLD 信号映射到趋势通道并换算单位`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options())

        val result = parse(card, FIRST_PLD_PATH, FileKind.PLD)

        assertThat(result.unknownLabels).isEmpty()
        assertThat(result.trends).hasSize(PLD_SERIES)
        assertThat(result.trends.map { it.channel }).containsExactlyInAnyOrder(
            TrendChannel.LEAK,
            TrendChannel.MASK_PRESSURE,
            TrendChannel.THERAPY_PRESSURE,
            TrendChannel.EPAP,
            TrendChannel.RESPIRATORY_RATE,
            TrendChannel.TIDAL_VOLUME,
            TrendChannel.MINUTE_VENTILATION,
            TrendChannel.SNORE_INDEX,
            TrendChannel.FLOW_LIMITATION,
        )
        result.trends.forEach { series -> assertPldSeries(series) }
        assertPldValues(result)
    }

    /* 每个 PLD 序列的公共形态:起点、间隔、样本数与来源路径 */
    private fun assertPldSeries(series: com.chuckiefan.somnipap.core.trend.TrendSeries) {
        assertThat(series.startedAt).isEqualTo(FIRST_SEGMENT_START)
        assertThat(series.sampleIntervalSeconds).isCloseTo(PLD_INTERVAL, within(WITHIN))
        assertThat(series.samples).hasSize(PLD_SAMPLES)
        assertThat(series.sourcePath).isEqualTo(FIRST_PLD_PATH)
    }

    /* 关键样本的期望值,一律经夹具期望值函数 */
    private fun assertPldValues(result: TrendResultBo) {
        val leak = result.trends.first { it.channel == TrendChannel.LEAK }
        assertThat(leak.samples[0]).isCloseTo(S10SyntheticCard.pldLeak(0), within(WITHIN))
        assertThat(leak.samples[31]).isCloseTo(S10SyntheticCard.pldLeak(1), within(WITHIN))
        val therapy = result.trends.first { it.channel == TrendChannel.THERAPY_PRESSURE }
        (0 until SAMPLES_PER_RECORD).forEach { k ->
            assertThat(therapy.samples[RECORD_1_OFFSET + k]).isCloseTo(S10SyntheticCard.pldPressure(1, k), within(WITHIN))
        }
        val tidal = result.trends.first { it.channel == TrendChannel.TIDAL_VOLUME }
        assertThat(tidal.samples[0]).isCloseTo(S10SyntheticCard.pldTidalVolume(0), within(WITHIN))
        val flowLimit = result.trends.first { it.channel == TrendChannel.FLOW_LIMITATION }
        assertThat(flowLimit.samples[0]).isCloseTo(S10SyntheticCard.pldFlowLimitation(0), within(WITHIN))
    }

    @Test
    fun `BRP 与 SAD 也生成序列`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options())

        val brp = parse(card, FIRST_BRP_PATH, FileKind.BRP)
        assertThat(brp.unknownLabels).isEmpty()
        assertThat(brp.trends.map { it.channel }).containsExactly(TrendChannel.FLOW, TrendChannel.THERAPY_PRESSURE)
        brp.trends.forEach { series ->
            assertThat(series.startedAt).isEqualTo(FIRST_SEGMENT_START)
            assertThat(series.sampleIntervalSeconds).isCloseTo(BRP_INTERVAL, within(WITHIN))
        }

        val sad = parse(card, FIRST_SAD_PATH, FileKind.SAD)
        assertThat(sad.unknownLabels).isEmpty()
        assertThat(sad.trends.map { it.channel }).containsExactly(TrendChannel.PULSE, TrendChannel.SPO2)
        sad.trends.forEach { series ->
            assertThat(series.startedAt).isEqualTo(FIRST_SEGMENT_START)
            assertThat(series.sampleIntervalSeconds).isCloseTo(SAD_INTERVAL, within(WITHIN))
        }
    }

    @Test
    fun `零记录文件不产生序列与未识别`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options())

        val result = parse(card, EMPTY_PLD_PATH, FileKind.PLD)

        assertThat(result.trends).isEmpty()
        assertThat(result.unknownLabels).isEmpty()
    }

    @Test
    fun `未收录的 PLD 信号标签进入未识别清单`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(unknownSignalLabel = "Foo"))

        val result = parse(card, FIRST_PLD_PATH, FileKind.PLD)

        /* 未识别信号插在 Crc16 之前,序列仍是 9 个 */
        assertThat(result.trends).hasSize(PLD_SERIES)
        assertThat(result.unknownLabels).hasSize(1)
        val unknown = result.unknownLabels[0]
        assertThat(unknown.kind).isEqualTo(UnknownLabelKind.SIGNAL)
        assertThat(unknown.signalIndex).isEqualTo(UNKNOWN_SIGNAL_INDEX)
        assertThat(unknown.label).isEqualTo("Foo")
    }

    /* 用读取门面构造解析入参:起点取文件头起始时刻,与装配层一致 */
    private fun parse(card: Path, relativePath: String, kind: FileKind): TrendResultBo =
        EdfFileReader.open(card.resolve(relativePath)).use { reader ->
            val startedAt = LocalDateTime.of(
                reader.header.startAt.year,
                reader.header.startAt.month,
                reader.header.startAt.day,
                reader.header.startAt.hour,
                reader.header.startAt.minute,
                reader.header.startAt.second,
            )
            ParseTrendAction().parse(ParseInputParam(reader, relativePath, startedAt, kind))
        }

    private companion object {
        const val FIRST_PLD_PATH = "DATALOG/20261130/20261130_213005_PLD.edf"
        const val FIRST_BRP_PATH = "DATALOG/20261130/20261130_213005_BRP.edf"
        const val FIRST_SAD_PATH = "DATALOG/20261130/20261130_213005_SAD.edf"
        const val EMPTY_PLD_PATH = "DATALOG/20261130/20261201_090000_PLD.edf"

        val FIRST_SEGMENT_START = S10SyntheticCard.sessionDateOf(0).atTime(21, 30, 5)

        const val PLD_SERIES = 9
        const val UNKNOWN_SIGNAL_INDEX = 9
        const val PLD_SAMPLES = 90
        const val SAMPLES_PER_RECORD = 30
        const val RECORD_1_OFFSET = 30
        const val WITHIN = 1e-9

        /* 间隔(秒)= 记录时长 ÷ 每记录采样数 */
        const val PLD_INTERVAL = 2.0
        const val BRP_INTERVAL = 0.04
        const val SAD_INTERVAL = 1.0
    }
}
