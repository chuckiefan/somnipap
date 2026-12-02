package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import com.chuckiefan.somnipap.resmed.biz.action.ParseAnnotationAction
import com.chuckiefan.somnipap.resmed.biz.action.ParseTrendAction
import com.chuckiefan.somnipap.resmed.biz.param.ParseInputParam
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDateTime

/** PLD 趋势解析(含同名双通道消歧)与 EVE/CSL 标注解析 */
class ParsePldAndEventsTest {
    @TempDir
    lateinit var tempDir: Path

    private val firstNightStart: LocalDateTime = LocalDateTime.of(2026, 11, 30, 21, 30, 5)

    private fun firstNightFile(
        card: Path,
        suffix: String,
    ): Path = card.resolve("DATALOG").resolve("20261130").resolve("20261130_213005_$suffix.edf")

    @Test
    fun `PLD 信号映射到趋势通道且采样间隔按记录时长计算`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1))

        EdfFileReader.open(firstNightFile(card, "PLD")).use { reader ->
            val result = ParseTrendAction().parse(ParseInputParam(reader, "DATALOG/20261130/20261130_213005_PLD.edf", firstNightStart))

            assertThat(result.unknownLabels).isEmpty()
            val channels = result.trends.associate { it.channel to it }
            assertThat(channels.keys).containsExactlyInAnyOrder(
                TrendChannel.LEAK,
                TrendChannel.THERAPY_PRESSURE,
                TrendChannel.MASK_PRESSURE,
                TrendChannel.RESPIRATORY_RATE,
            )
            val leak = channels.getValue(TrendChannel.LEAK)
            assertThat(leak.sampleIntervalSeconds).isEqualTo(2.0)
            assertThat(leak.startedAt).isEqualTo(firstNightStart)
            (0 until S10SyntheticCard.PLD_RECORDS).forEach { r ->
                assertThat(leak.samples[r]).isCloseTo(S10SyntheticCard.leakValue(r), org.assertj.core.data.Offset.offset(1e-9))
            }
            val respRate = channels.getValue(TrendChannel.RESPIRATORY_RATE)
            (0 until S10SyntheticCard.PLD_RECORDS).forEach { r ->
                assertThat(respRate.samples[r]).isCloseTo(S10SyntheticCard.respRateValue(r), org.assertj.core.data.Offset.offset(1e-6))
            }
        }
    }

    @Test
    fun `同名双通道按出现顺序分派候选通道`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1))

        EdfFileReader.open(firstNightFile(card, "PLD")).use { reader ->
            val result = ParseTrendAction().parse(ParseInputParam(reader, "DATALOG/20261130/20261130_213005_PLD.edf", firstNightStart))

            val therapy = result.trends.first { it.channel == TrendChannel.THERAPY_PRESSURE }
            val mask = result.trends.first { it.channel == TrendChannel.MASK_PRESSURE }
            assertThat(therapy.samples).containsExactly(8.0, 9.0, 10.0, 11.0, 12.0, 13.0)
            assertThat(mask.samples).containsExactly(40.0, 41.0, 42.0, 43.0, 44.0, 45.0)
        }
    }

    @Test
    fun `未收录的 PLD 信号标签进入未识别清单且样本不进通道`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(
            card,
            S10SyntheticCard.Options(nights = 1, unknownSignalLabel = "Mystery Signal"),
        )

        EdfFileReader.open(firstNightFile(card, "PLD")).use { reader ->
            val result = ParseTrendAction().parse(ParseInputParam(reader, "DATALOG/20261130/20261130_213005_PLD.edf", firstNightStart))

            assertThat(result.unknownLabels).hasSize(1)
            val unknown = result.unknownLabels[0]
            assertThat(unknown.kind).isEqualTo(UnknownLabelKind.SIGNAL)
            assertThat(unknown.signalIndex).isEqualTo(4)
            assertThat(unknown.label).isEqualTo("Mystery Signal")
            assertThat(result.trends).hasSize(4)
        }
    }

    @Test
    fun `EVE 标注解析为呼吸事件且时刻为文件起点加相对偏移`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1))

        EdfFileReader.open(firstNightFile(card, "EVE")).use { reader ->
            val result = ParseAnnotationAction().parse(ParseInputParam(reader, "DATALOG/20261130/20261130_213005_EVE.edf", firstNightStart))

            assertThat(result.unknownLabels).isEmpty()
            assertThat(result.events).hasSize(2)
            val apnea = result.events[0]
            assertThat(apnea.type).isEqualTo(RespiratoryEventType.OBSTRUCTIVE_APNEA)
            assertThat(apnea.occurredAt).isEqualTo(LocalDateTime.of(2026, 11, 30, 22, 30, 5))
            assertThat(apnea.durationSeconds).isEqualTo(15.0)
            val hypopnea = result.events[1]
            assertThat(hypopnea.type).isEqualTo(RespiratoryEventType.HYPOPNEA)
            assertThat(hypopnea.occurredAt).isEqualTo(LocalDateTime.of(2026, 11, 30, 23, 30, 5))
            assertThat(hypopnea.durationSeconds).isEqualTo(10.0)
        }
    }

    @Test
    fun `CSL 标注解析为陈施周期`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1))

        EdfFileReader.open(firstNightFile(card, "CSL")).use { reader ->
            val result = ParseAnnotationAction().parse(ParseInputParam(reader, "DATALOG/20261130/20261130_213005_CSL.edf", firstNightStart))

            assertThat(result.events).hasSize(1)
            assertThat(result.events[0].type).isEqualTo(RespiratoryEventType.CHEYNE_STOKES)
            assertThat(result.events[0].occurredAt).isEqualTo(LocalDateTime.of(2026, 11, 30, 22, 0, 5))
        }
    }

    @Test
    fun `未收录的事件文本进入未识别清单`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(
            card,
            S10SyntheticCard.Options(nights = 1, unknownEventText = "Mystery Event"),
        )

        EdfFileReader.open(firstNightFile(card, "EVE")).use { reader ->
            val result = ParseAnnotationAction().parse(ParseInputParam(reader, "DATALOG/20261130/20261130_213005_EVE.edf", firstNightStart))

            assertThat(result.unknownLabels).hasSize(1)
            assertThat(result.unknownLabels[0].kind).isEqualTo(UnknownLabelKind.EVENT)
            assertThat(result.unknownLabels[0].signalIndex).isNull()
            assertThat(result.unknownLabels[0].label).isEqualTo("Mystery Event")
            assertThat(result.events).hasSize(2)
        }
    }
}
