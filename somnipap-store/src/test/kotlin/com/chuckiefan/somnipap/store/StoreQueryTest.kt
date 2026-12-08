package com.chuckiefan.somnipap.store

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.core.query.EventPage
import com.chuckiefan.somnipap.core.query.EventQuery
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.store.api.sdk.SomniPapStore
import com.chuckiefan.somnipap.store.biz.param.ImportParam
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDate

/** 查询接口行为:夜列表、单夜详情、聚合趋势、事件页、跨夜统计与未识别标签 */
class StoreQueryTest {
    @TempDir
    lateinit var tempDir: Path

    private val firstNight: LocalDate
        get() = StoreCardFixtures.firstNight()

    private fun store(): SomniPapStore = SomniPapStore(tempDir.resolve("somnipap.db"))

    private fun archiveDir(): Path = tempDir.resolve("archive")

    private fun cardRoot(): Path = tempDir.resolve("card")

    /* 夹具清单导入:归档目录与夹具样本加载函数统一在此给出 */
    private fun importFixture(
        store: SomniPapStore,
        nights: Int,
        options: StoreCardFixtures.InventoryOptions = StoreCardFixtures.InventoryOptions(),
    ) {
        val request =
            ImportParam(
                cardRoot(),
                StoreCardFixtures.inventoryOf(nights, options),
                archiveDir(),
                sampleLoader = StoreCardFixtures::sampleLoader,
            )
        store.import(request)
    }

    @Test
    fun `夜列表返回概要且 limit 截断`() {
        StoreCardFixtures.writeCardFiles(cardRoot(), nights = 2)
        val store = store()
        importFixture(store, nights = 2)
        val query = store.query()

        val nights = query.listSessions(null, null, 10)

        assertThat(nights).hasSize(2)
        assertThat(nights[0].sessionDate).isEqualTo(firstNight)
        assertThat(nights[0].ahi).isEqualTo(4.5)
        assertThat(nights[0].durationMinutes).isEqualTo(420.0)
        assertThat(nights[1].ahi).isEqualTo(5.5)

        /* limit 截断时保留最近的夜 */
        assertThat(query.listSessions(null, null, 1).map { it.sessionDate }).containsExactly(firstNight.plusDays(1))
        assertThat(query.listSessions(firstNight, firstNight, 10)).hasSize(1)
        assertThat(query.listSessions(firstNight.plusDays(5), null, 10)).isEmpty()
    }

    @Test
    fun `夜列表超限时保留最近的夜并按日期升序输出`() {
        StoreCardFixtures.writeCardFiles(cardRoot(), nights = 3)
        val store = store()
        importFixture(store, nights = 3)

        val dates = store.query().listSessions(null, null, 2).map { it.sessionDate }

        assertThat(dates).containsExactly(firstNight.plusDays(1), firstNight.plusDays(2))
    }

    @Test
    fun `单夜详情含汇总与数据概况`() {
        StoreCardFixtures.writeCardFiles(cardRoot(), nights = 1)
        val store = store()
        importFixture(store, nights = 1)
        val query = store.query()

        val detail = query.sessionDetail(firstNight)

        assertThat(detail).isNotNull
        assertThat(detail!!.summary!!.ahi).isEqualTo(4.5)
        assertThat(detail.fileCount).isEqualTo(2)
        assertThat(detail.unknownLabelCount).isZero()
        assertThat(detail.settings).isNull()
        assertThat(query.sessionDetail(firstNight.plusDays(9))).isNull()
    }

    @Test
    fun `聚合趋势按区间归并且尾部截断`() {
        StoreCardFixtures.writeCardFiles(cardRoot(), nights = 1)
        val store = store()
        importFixture(store, nights = 1)
        val query = store.query()

        val set = query.trendSeries(firstNight, listOf(TrendChannel.LEAK, TrendChannel.IPAP), 5)

        assertThat(set).isNotNull
        assertThat(set!!.intervalMinutes).isEqualTo(5)
        /* 漏气 6 个样本(12 秒)落在第 0 个区间,均值 12.5;IPAP 无数据不返回 */
        assertThat(set.series).hasSize(1)
        val leak = set.series[0]
        assertThat(leak.channel).isEqualTo(TrendChannel.LEAK)
        assertThat(leak.points).hasSize(1)
        assertThat(leak.points[0]).isNotNull
        assertThat(leak.points[0]!!).isCloseTo(12.5, within(0.001))
        assertThat(query.trendSeries(firstNight.plusDays(3), listOf(TrendChannel.LEAK), 5)).isNull()
    }

    @Test
    fun `聚合趋势以夜起点作时间锚点`() {
        StoreCardFixtures.writeCardFiles(cardRoot(), nights = 1)
        val store = store()
        importFixture(store, nights = 1)

        val set = store.query().trendSeries(firstNight, listOf(TrendChannel.LEAK), 5)

        /* 第 i 个点覆盖 [夜起点 + i × 区间, 夜起点 + (i + 1) × 区间);夹具夜起点是 21:30:05 */
        assertThat(requireNotNull(set).startAt).isEqualTo(firstNight.atTime(21, 30, 5))
    }

    @Test
    fun `事件页含截断标记与绝对时刻`() {
        StoreCardFixtures.writeCardFiles(cardRoot(), nights = 1)
        val store = store()
        importFixture(store, nights = 1)
        val query = store.query()

        val page = query.events(EventQuery(firstNight, null, 1))

        assertThat(page.total).isEqualTo(2)
        assertThat(page.truncated).isTrue()
        assertThat(page.events).hasSize(1)
        assertThat(page.events[0].type).isEqualTo(RespiratoryEventType.OBSTRUCTIVE_APNEA)
        assertThat(page.events[0].occurredAt).isEqualTo(firstNight.atTime(22, 30, 5))
        assertThat(page.events[0].durationSeconds).isEqualTo(15.0)

        val hypopneas = query.events(EventQuery(firstNight, RespiratoryEventType.HYPOPNEA, 10))
        assertThat(hypopneas.total).isEqualTo(1)
        assertThat(hypopneas.truncated).isFalse()
        assertThat(query.events(EventQuery(firstNight.plusDays(4), null, 10)))
            .isEqualTo(EventPage(firstNight.plusDays(4), 0, false, emptyList()))
    }

    @Test
    fun `事件页按偏移续取且负偏移按零处理`() {
        StoreCardFixtures.writeCardFiles(cardRoot(), nights = 1)
        val store = store()
        importFixture(store, nights = 1)
        val query = store.query()

        val first = query.events(EventQuery(firstNight, null, 1, 0))
        val second = query.events(EventQuery(firstNight, null, 1, 1))

        assertThat(first.nextOffset).isEqualTo(1)
        assertThat(first.events.map { it.type }).containsExactly(RespiratoryEventType.OBSTRUCTIVE_APNEA)
        assertThat(second.nextOffset).isNull()
        assertThat(second.events.map { it.type }).containsExactly(RespiratoryEventType.HYPOPNEA)
        assertThat(query.events(EventQuery(firstNight, null, 1, -5)).events.map { it.type })
            .containsExactly(RespiratoryEventType.OBSTRUCTIVE_APNEA)
        assertThat(query.events(EventQuery(firstNight, null, 1, 99)).nextOffset).isNull()
    }

    @Test
    fun `跨夜统计给出均值与中位数`() {
        StoreCardFixtures.writeCardFiles(cardRoot(), nights = 3)
        val store = store()
        importFixture(store, nights = 3)
        val query = store.query()

        val stats = query.periodStatistics(firstNight, firstNight.plusDays(2), listOf(SummaryMetric.AHI))

        assertThat(stats.nights).hasSize(3)
        val ahi = stats.metricStatistics[SummaryMetric.AHI]!!
        assertThat(ahi.nights).isEqualTo(3)
        assertThat(ahi.mean!!).isCloseTo(5.5, within(0.001))
        assertThat(ahi.median!!).isCloseTo(5.5, within(0.001))
    }

    @Test
    fun `未识别标签按夜归组报告`() {
        StoreCardFixtures.writeCardFiles(cardRoot(), nights = 1)
        val store = store()
        val label = UnknownLabel(StoreCardFixtures.pldPath(firstNight), UnknownLabelKind.SIGNAL, 4, "Mystery Signal")
        importFixture(store, nights = 1, StoreCardFixtures.InventoryOptions(unknownLabel = label))
        val query = store.query()

        val report = (query as com.chuckiefan.somnipap.store.biz.manager.QueryManager).unknownLabels()

        assertThat(report).hasSize(1)
        assertThat(report[0].sessionDate).isEqualTo(firstNight)
        assertThat(report[0].labels).containsExactly(label)
    }

    @Test
    fun `设备概况与治疗设置的空态`() {
        StoreCardFixtures.writeCardFiles(cardRoot(), nights = 1)
        val store = store()
        importFixture(store, nights = 1)
        val query = store.query()

        val overview = query.deviceOverview()
        assertThat(overview).isNotNull
        assertThat(overview!!.serialNumber).isEqualTo(StoreCardFixtures.SERIAL)
        assertThat(overview.sessionCount).isEqualTo(1)
        assertThat(overview.firstSessionDate).isEqualTo(firstNight)
        assertThat(overview.lastImportAt).isNotNull()

        /* 合成清单不带设置:返回 null 而非抛错 */
        assertThat(query.therapySettings(firstNight)).isNull()
        assertThat(query.therapySettings(null)).isNull()
    }
}
