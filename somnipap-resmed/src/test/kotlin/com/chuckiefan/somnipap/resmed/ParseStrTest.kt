package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import com.chuckiefan.somnipap.edf.testing.EdfFixtureWriter
import com.chuckiefan.somnipap.edf.testing.FixtureRecord
import com.chuckiefan.somnipap.edf.testing.FixtureSignal
import com.chuckiefan.somnipap.edf.testing.FixtureSpec
import com.chuckiefan.somnipap.resmed.biz.action.ParseStrAction
import com.chuckiefan.somnipap.resmed.biz.bo.DailySummaryBo
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.LocalDateTime

/** STR 每日汇总解析:记录日期、汇总指标与治疗设置 */
class ParseStrTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `STR 记录解析出治疗日、汇总指标与治疗设置`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options())

        EdfFileReader.open(card.resolve("STR.edf")).use { reader ->
            val days = ParseStrAction().parse(reader, "STR.edf")

            /* 3 个治疗夜加 1 个未使用的闲置日 */
            assertThat(days).hasSize(RECORDS)
            assertThat(days.map { it.sessionDate }).containsExactly(
                S10SyntheticCard.sessionDateOf(0),
                S10SyntheticCard.sessionDateOf(1),
                S10SyntheticCard.sessionDateOf(2),
                S10SyntheticCard.sessionDateOf(3),
            )
            days.take(NIGHTS).forEachIndexed { n, day -> assertUsedDay(day, n) }
            assertIdleDay(days[NIGHTS])
        }
    }

    /* 治疗夜 n 的指标与治疗设置 */
    private fun assertUsedDay(day: DailySummaryBo, n: Int) {
        assertThat(day.metrics[SummaryMetric.AHI]).isCloseTo(S10SyntheticCard.ahi(n), within(WITHIN))
        assertThat(day.metrics[SummaryMetric.AI]).isCloseTo(S10SyntheticCard.ai(n), within(WITHIN))
        assertThat(day.metrics[SummaryMetric.HI]).isCloseTo(S10SyntheticCard.hi(n), within(WITHIN))
        assertThat(day.metrics[SummaryMetric.LEAK_MEDIAN]).isCloseTo(S10SyntheticCard.leakMedian(n), within(WITHIN))
        assertThat(day.metrics[SummaryMetric.LEAK_95P]).isCloseTo(S10SyntheticCard.leak95p(n), within(WITHIN))
        assertThat(day.metrics[SummaryMetric.LEAK_MAX]).isCloseTo(S10SyntheticCard.leakMax(), within(WITHIN))
        assertThat(day.metrics[SummaryMetric.PRESSURE_MEDIAN]).isCloseTo(S10SyntheticCard.pressureMedian(n), within(WITHIN))
        /* 治疗压力三元组落点是 TgtIPAP 的中位数、95 分位与最大值(不是 TgtEPAP) */
        assertThat(day.metrics[SummaryMetric.PRESSURE_95P]).isCloseTo(S10SyntheticCard.pressure95p(n), within(WITHIN))
        assertThat(day.metrics[SummaryMetric.PRESSURE_MAX]).isCloseTo(S10SyntheticCard.pressureMax(n), within(WITHIN))
        assertThat(day.metrics[SummaryMetric.TIDAL_VOLUME_MEDIAN]).isCloseTo(S10SyntheticCard.tidalVolumeMedian(), within(WITHIN))
        assertThat(
            day.metrics[SummaryMetric.MINUTE_VENTILATION_MEDIAN],
        ).isCloseTo(S10SyntheticCard.minuteVentilationMedian(n), within(WITHIN))
        assertThat(day.metrics[SummaryMetric.MASK_ON_MINUTES]).isCloseTo(S10SyntheticCard.maskOnMinutes(n), within(WITHIN))
        val settings = requireNotNull(day.settings)
        assertThat(settings.minPressure).isCloseTo(S10SyntheticCard.minPressure(n), within(WITHIN))
        assertThat(settings.maxPressure).isCloseTo(S10SyntheticCard.maxPressure(), within(WITHIN))
        assertThat(settings.eprLevel).isEqualTo(S10SyntheticCard.eprLevel().toInt())
        /* mode 与 eprType 按对照表转成名称(夹具的两个代码都是 1) */
        assertThat(settings.mode).isEqualTo(MODE_NAME)
        assertThat(settings.eprType).isEqualTo(EPR_TYPE_NAME)
        assertThat(day.unknownLabels).isEmpty()
    }

    /* 闲置日:全信号 -1 读出 NaN,无指标、无设置 */
    private fun assertIdleDay(day: DailySummaryBo) {
        assertThat(day.metrics).isEmpty()
        assertThat(day.settings).isNull()
    }

    @Test
    fun `记录日期取自 Date 信号`() {
        val card = tempDir.resolve("card")
        /* 文件头起始时刻故意比 Date 给的日期早几天 */
        val dateDay = LocalDate.of(2026, 3, 15)
        val values =
            listOf(
                SignalValue(dateSignal(), dateDay.toEpochDay().toInt()),
                SignalValue(metricSignal("AHI"), digital = 45),
            )
        writeStr(card, dateDay.minusDays(5).atTime(12, 0, 0), StrSpec(values, records = 1))

        EdfFileReader.open(card.resolve("STR.edf")).use { reader ->
            val days = ParseStrAction().parse(reader, "STR.edf")

            assertThat(days).hasSize(1)
            assertThat(days[0].sessionDate).isEqualTo(dateDay)
        }
    }

    @Test
    fun `Date 信号缺失时按文件起始时刻与记录时长推算`() {
        val card = tempDir.resolve("card")
        /* 起始时刻在正午之后,按正午切分归属当日;下一条记录落到次日夜 */
        val start = LocalDateTime.of(2026, 11, 30, 21, 30, 0)
        writeStr(card, start, StrSpec(listOf(SignalValue(metricSignal("AHI"), digital = 45)), records = 2))

        EdfFileReader.open(card.resolve("STR.edf")).use { reader ->
            val days = ParseStrAction().parse(reader, "STR.edf")

            assertThat(days.map { it.sessionDate })
                .containsExactly(S10SyntheticCard.sessionDateOf(0), S10SyntheticCard.sessionDateOf(1))
        }
    }

    @Test
    fun `未收录的 STR 信号标签进入未识别清单且数值不进指标`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1, unknownStrSignalLabel = "Foo.50"))
        val defaultCard = tempDir.resolve("default")
        S10SyntheticCard.writeCard(defaultCard, S10SyntheticCard.Options(nights = 1))

        val days = parseStr(card)
        val defaultDays = parseStr(defaultCard)

        /* 每条记录各有一条未识别标签 */
        assertThat(days).hasSize(defaultDays.size)
        days.forEach { day -> assertThat(day.unknownLabels).hasSize(1) }
        val unknown = days[0].unknownLabels[0]
        assertThat(unknown.kind).isEqualTo(UnknownLabelKind.SIGNAL)
        /* 80 个实测信号之后追加的第 81 个 */
        assertThat(unknown.signalIndex).isEqualTo(STR_SIGNAL_COUNT)
        assertThat(unknown.label).isEqualTo("Foo.50")
        /* 指标与默认选项相同:未收录标签的样本不产生指标 */
        days.zip(defaultDays).forEach { (day, default) -> assertThat(day.metrics).isEqualTo(default.metrics) }
    }

    @Test
    fun `EPR 未启用时级别为空`() {
        val card = tempDir.resolve("card")
        val values =
            listOf(
                SignalValue(pressSignal("S.AS.MinPress"), MIN_PRESS_DIGITAL),
                SignalValue(pressSignal("S.AS.MaxPress"), MAX_PRESS_DIGITAL),
                SignalValue(flagSignal("S.EPR.EPREnable"), EPR_DISABLE),
                SignalValue(eprLevelSignal(), EPR_LEVEL_DIGITAL),
            )
        writeStr(card, LocalDateTime.of(2026, 11, 30, 12, 0, 0), StrSpec(values, records = 1))

        EdfFileReader.open(card.resolve("STR.edf")).use { reader ->
            val days = ParseStrAction().parse(reader, "STR.edf")

            val settings = requireNotNull(days[0].settings)
            assertThat(settings.eprLevel).isNull()
            assertThat(settings.minPressure).isCloseTo(MIN_PRESS_PHYSICAL, within(WITHIN))
            assertThat(settings.maxPressure).isCloseTo(MAX_PRESS_PHYSICAL, within(WITHIN))
        }
    }

    @Test
    fun `治疗模式与 EPR 类型按对照表转成名称`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1))

        /* 夹具的 Mode 与 S.EPR.EPRType 都是代码 1 */
        val settings = requireNotNull(parseStr(card)[0].settings)
        assertThat(settings.mode).isEqualTo(MODE_NAME)
        assertThat(settings.eprType).isEqualTo(EPR_TYPE_NAME)
    }

    @Test
    fun `未收录的治疗模式与 EPR 类型代码为空`() {
        val card = tempDir.resolve("card")
        val values =
            listOf(
                SignalValue(flagSignal("Mode"), UNLISTED_CODE),
                SignalValue(flagSignal("S.EPR.EPRType"), UNLISTED_CODE),
                SignalValue(pressSignal("S.AS.MinPress"), MIN_PRESS_DIGITAL),
            )
        writeStr(card, LocalDateTime.of(2026, 11, 30, 12, 0, 0), StrSpec(values, records = 1))

        val settings = requireNotNull(parseStr(card)[0].settings)
        assertThat(settings.mode).isNull()
        assertThat(settings.eprType).isNull()
        assertThat(settings.minPressure).isCloseTo(MIN_PRESS_PHYSICAL, within(WITHIN))
    }

    @Test
    fun `只有治疗模式可识别时也有治疗设置`() {
        val card = tempDir.resolve("card")
        /* 压力与 EPR 信号都不在,仅凭模式也产出治疗设置 */
        val values = listOf(SignalValue(flagSignal("Mode"), LISTED_CODE))
        writeStr(card, LocalDateTime.of(2026, 11, 30, 12, 0, 0), StrSpec(values, records = 1))

        val settings = requireNotNull(parseStr(card)[0].settings)
        assertThat(settings.mode).isEqualTo(MODE_NAME)
        assertThat(settings.minPressure).isNull()
        assertThat(settings.maxPressure).isNull()
        assertThat(settings.eprType).isNull()
        assertThat(settings.eprLevel).isNull()
    }

    /* 单文件的 STR 解析 */
    private fun parseStr(card: Path): List<DailySummaryBo> =
        EdfFileReader.open(card.resolve("STR.edf")).use { reader -> ParseStrAction().parse(reader, "STR.edf") }

    /* ---- 手写 STR 的辅助:最小信号集,量程取夹具同款 ---- */

    /* 手写 STR 的一个信号及其整条记录的取值 */
    private data class SignalValue(val signal: FixtureSignal, val digital: Int)

    /* 手写 STR 的内容定义 */
    private data class StrSpec(val values: List<SignalValue>, val records: Int)

    /* 最小 STR:每条记录各信号整条取同一样本值 */
    private fun writeStr(card: Path, start: LocalDateTime, spec: StrSpec) {
        Files.createDirectories(card)
        EdfFixtureWriter.write(
            FixtureSpec(
                path = card.resolve("STR.edf"),
                patient = "X X X X",
                recording = "Startdate X X X X X X",
                reserved = "EDF",
                start = start,
                recordDurationSeconds = RECORD_DURATION_SECONDS,
                signals = spec.values.map { it.signal },
                records =
                (0 until spec.records).map {
                    FixtureRecord(spec.values.map { entry -> ShortArray(entry.signal.samplesPerRecord) { entry.digital.toShort() } })
                },
            ),
        )
    }

    /* Date 信号:0..24836 ↔ 0..24836(值为距 1970-01-01 的天数) */
    private fun dateSignal(): FixtureSignal = FixtureSignal(
        "Date",
        unit = "",
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 24836.0,
        digitalMinimum = 0,
        digitalMaximum = 24836,
    )

    /* 汇总指数信号:0..240 ↔ 0..2400 */
    private fun metricSignal(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = "",
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 240.0,
        digitalMinimum = 0,
        digitalMaximum = 2400,
    )

    /* 压力设定信号:4..20 ↔ 200..1000 */
    private fun pressSignal(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = "cmH2O",
        samplesPerRecord = 1,
        physicalMinimum = 4.0,
        physicalMaximum = 20.0,
        digitalMinimum = 200,
        digitalMaximum = 1000,
    )

    /* 开关型设定信号:0..16 ↔ 0..16 */
    private fun flagSignal(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = "",
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 16.0,
        digitalMinimum = 0,
        digitalMaximum = 16,
    )

    /* EPR 档位信号:1..3 ↔ 50..150 */
    private fun eprLevelSignal(): FixtureSignal = FixtureSignal(
        "S.EPR.Level",
        unit = "cmH2O",
        samplesPerRecord = 1,
        physicalMinimum = 1.0,
        physicalMaximum = 3.0,
        digitalMinimum = 50,
        digitalMaximum = 150,
    )

    private companion object {
        const val NIGHTS = 3
        const val RECORDS = 4
        const val STR_SIGNAL_COUNT = 80
        const val RECORD_DURATION_SECONDS = 86400L
        const val WITHIN = 1e-9

        /* 项目方确认过的治疗模式与 EPR 类型名称(代码 1) */
        const val MODE_NAME = "全自动正压通气"
        const val EPR_TYPE_NAME = "全部时间"

        /* 治疗模式与 EPR 类型的设备代码:1 已收录,2 未收录 */
        const val LISTED_CODE = 1
        const val UNLISTED_CODE = 2

        /* EPR 关闭场景的手写信号值 */
        const val EPR_DISABLE = 0
        const val MIN_PRESS_DIGITAL = 300
        const val MAX_PRESS_DIGITAL = 700
        const val EPR_LEVEL_DIGITAL = 100

        /* 压力设定的物理期望:4 + (数字值 − 200) × 16 ÷ 800 */
        const val MIN_PRESS_PHYSICAL = 4.0 + (MIN_PRESS_DIGITAL - 200) * 16.0 / 800.0
        const val MAX_PRESS_PHYSICAL = 4.0 + (MAX_PRESS_DIGITAL - 200) * 16.0 / 800.0
    }
}
