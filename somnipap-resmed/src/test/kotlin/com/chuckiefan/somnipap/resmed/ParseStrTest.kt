package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import com.chuckiefan.somnipap.resmed.biz.action.ParseStrAction
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDate

/** STR 每日汇总解析:每条记录对应一个治疗日的指标 */
class ParseStrTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `STR 每条记录解析为对应治疗日的汇总指标`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 3))

        EdfFileReader.open(card.resolve("STR.edf")).use { reader ->
            val days = ParseStrAction().parse(reader, "STR.edf")

            assertThat(days).hasSize(3)
            assertThat(days.map { it.sessionDate })
                .containsExactly(
                    LocalDate.of(2026, 11, 30),
                    LocalDate.of(2026, 12, 1),
                    LocalDate.of(2026, 12, 2),
                )
            days.forEachIndexed { n, day ->
                assertThat(day.metrics[SummaryMetric.AHI]).isCloseTo(S10SyntheticCard.ahiValue(n), within(1e-9))
                assertThat(day.metrics[SummaryMetric.LEAK_MEDIAN])
                    .isCloseTo(S10SyntheticCard.leakMedianValue(n), within(1e-9))
                assertThat(day.metrics[SummaryMetric.MASK_ON_MINUTES])
                    .isCloseTo(S10SyntheticCard.maskOnMinutesValue(n), within(1e-9))
            }
            assertThat(days.all { it.unknownLabels.isEmpty() }).isTrue()
        }
    }

    @Test
    fun `未收录的 STR 信号标签进入未识别清单且数值不进指标`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(
            card,
            S10SyntheticCard.Options(nights = 1, unknownStrSignalLabel = "Mystery Metric"),
        )

        EdfFileReader.open(card.resolve("STR.edf")).use { reader ->
            val days = ParseStrAction().parse(reader, "STR.edf")

            assertThat(days).hasSize(1)
            assertThat(days[0].metrics[SummaryMetric.AHI]).isCloseTo(S10SyntheticCard.ahiValue(0), within(1e-9))
            /* 未收录标签的样本不产生指标 */
            assertThat(days[0].metrics).containsOnlyKeys(SummaryMetric.AHI, SummaryMetric.LEAK_MEDIAN, SummaryMetric.MASK_ON_MINUTES)
            assertThat(days[0].unknownLabels).hasSize(1)
            val unknown = days[0].unknownLabels[0]
            assertThat(unknown.kind).isEqualTo(UnknownLabelKind.SIGNAL)
            assertThat(unknown.signalIndex).isEqualTo(3)
            assertThat(unknown.label).isEqualTo("Mystery Metric")
        }
    }
}
