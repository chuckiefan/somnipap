package com.chuckiefan.somnipap.cli

import com.chuckiefan.somnipap.cli.biz.action.RenderInventoryAction
import com.chuckiefan.somnipap.core.device.DeviceInfo
import com.chuckiefan.somnipap.core.event.RespiratoryEvent
import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.ParsedFile
import com.chuckiefan.somnipap.core.inventory.SessionInventory
import com.chuckiefan.somnipap.core.inventory.TherapySession
import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.core.summary.SessionSummary
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.core.trend.TrendSeries
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** 清单渲染:逐夜一行如实呈现文件构成与使用时长,未识别标签去重,跳过文件按扩展名汇总 */
class RenderInventoryActionTest {
    @Test
    fun `逐夜一行列出文件构成与使用时长`() {
        val night = oneNight().copy(
            files = listOf(
                fileOf(FileKind.PLD, 1, PLD_RECORDS),
                fileOf(FileKind.PLD, 2, EMPTY_RECORDS),
                fileOf(FileKind.BRP, 1, BRP_RECORDS),
                fileOf(FileKind.EVE, 1, EVE_RECORDS),
                fileOf(FileKind.STR, 1, STR_RECORDS),
            ),
            summary = summaryOf(ahi = 4.5, maskOnMinutes = 420.4),
            trends = trendsOf(TREND_COUNT),
            events = eventsOf(EVENT_COUNT),
        )

        val lines = RenderInventoryAction().render(inventoryOf(listOf(night)))

        assertThat(lines[1]).isEqualTo(
            "2026-11-30  文件 4(PLD×2/BRP×1/EVE×1;空段 1)  使用 420 min  AHI 4.5  趋势 3 段  事件 2  未识别 0",
        )
    }

    @Test
    fun `没有 STR 汇总的夜显示占位符`() {
        val lines = RenderInventoryAction().render(inventoryOf(listOf(oneNight())))

        assertThat(lines[1]).contains("使用 - min  AHI -")
    }

    @Test
    fun `未识别标签按种类加标签去重并保留首次出现的文件`() {
        val night = oneNight().copy(
            unknownLabels = listOf(
                UnknownLabel("a.edf", UnknownLabelKind.SIGNAL, 0, "Foo"),
                UnknownLabel("b.edf", UnknownLabelKind.SIGNAL, 1, "Foo"),
                UnknownLabel("a.edf", UnknownLabelKind.EVENT, null, "Bar"),
            ),
        )

        val lines = RenderInventoryAction().render(inventoryOf(listOf(night)))

        assertThat(lines[2]).isEqualTo("    未识别 signal \"Foo\"(a.edf)")
        assertThat(lines[3]).isEqualTo("    未识别 event \"Bar\"(a.edf)")
        /* 头部、夜行加两条未识别行,末尾还有闲置行 */
        assertThat(lines).hasSize(5)
    }

    @Test
    fun `跳过的非数据文件按扩展名汇总成一行`() {
        val skipped = listOf(
            "DATALOG/20261130/a.edf.crc",
            "Journal.dat",
            "Identification.tgt",
            "SETTINGS/ABR.log",
            "noext",
        )

        val lines = RenderInventoryAction().render(inventoryOf(sessions = emptyList(), skippedFiles = skipped))

        assertThat(lines[1])
            .isEqualTo("跳过非数据文件:.crc ×1/.dat ×1/.log ×1/.tgt ×1/(无扩展名) ×1")
    }

    @Test
    fun `末尾报告未成夜的无使用治疗日数量`() {
        val idle = listOf(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 4))
        val withIdle = RenderInventoryAction().render(inventoryOf(idleSessionDates = idle))
        val withoutIdle = RenderInventoryAction().render(inventoryOf(sessions = emptyList()))

        assertThat(withIdle.last()).isEqualTo("未成夜的无使用治疗日 2 天")
        assertThat(withoutIdle.last()).isEqualTo("未成夜的无使用治疗日 0 天")
    }

    @Test
    fun `没有治疗夜时头部不带日期范围`() {
        val lines = RenderInventoryAction().render(inventoryOf(sessions = emptyList()))

        assertThat(lines[0]).endsWith("治疗夜 0 夜")
    }

    /* 单夜清单基例:无汇总、无趋势、无事件、无未识别;需要差异时用 copy 覆盖对应字段 */
    private fun oneNight(): SessionInventory = SessionInventory(
        session = TherapySession(NIGHT_START.toLocalDate()),
        files = defaultFiles(),
        summary = null,
        settings = null,
        trends = emptyList(),
        events = emptyList(),
        unknownLabels = emptyList(),
    )

    /* 默认文件:PLD 两条其中一条零记录,另带 BRP 与 EVE */
    private fun defaultFiles(): List<ParsedFile> = listOf(
        fileOf(FileKind.PLD, 1, PLD_RECORDS),
        fileOf(FileKind.PLD, 2, EMPTY_RECORDS),
        fileOf(FileKind.BRP, 1, BRP_RECORDS),
        fileOf(FileKind.EVE, 1, EVE_RECORDS),
    )

    /* 单个文件条目:路径带序号,记录数由调用方给 */
    private fun fileOf(kind: FileKind, index: Int, recordCount: Int): ParsedFile =
        ParsedFile("DATALOG/20261130/${index}_213005_${kind.name}.edf", kind, NIGHT_START, recordCount, true)

    /* 汇总:只给 AHI 与使用时长,其余统计为 null */
    private fun summaryOf(ahi: Double?, maskOnMinutes: Double?): SessionSummary = SessionSummary(
        ahi = ahi,
        ai = null,
        hi = null,
        leakMedian = null,
        leak95p = null,
        leakMax = null,
        pressureMedian = null,
        pressure95p = null,
        pressureMax = null,
        tidalVolumeMedian = null,
        minuteVentilationMedian = null,
        maskOnMinutes = maskOnMinutes,
    )

    /* count 条趋势描述:通道、来源路径随意,断言只看条数 */
    private fun trendsOf(count: Int): List<TrendSeries> =
        (0 until count).map { TrendSeries(TrendChannel.LEAK, NIGHT_START, 2.0, it.toLong(), "DATALOG/20261130/1_213005_PLD.edf") }

    /* count 条事件:类型随意,断言只看条数 */
    private fun eventsOf(count: Int): List<RespiratoryEvent> =
        (0 until count).map { RespiratoryEvent(RespiratoryEventType.HYPOPNEA, NIGHT_START, null, "DATALOG/20261130/1_213005_EVE.edf") }

    /* 全卡清单:设备、夜、跳过文件与闲置日都可由调用方替换 */
    private fun inventoryOf(
        sessions: List<SessionInventory> = listOf(oneNight()),
        skippedFiles: List<String> = emptyList(),
        idleSessionDates: List<LocalDate> = emptyList(),
    ): CardInventory = CardInventory(DeviceInfo("SN-001", "ResMed"), sessions, skippedFiles, idleSessionDates)

    private companion object {
        val NIGHT_START: LocalDateTime = LocalDateTime.of(2026, 11, 30, 21, 30, 5)

        const val PLD_RECORDS = 6

        const val BRP_RECORDS = 1

        const val EVE_RECORDS = 2

        const val STR_RECORDS = 4

        const val EMPTY_RECORDS = 0

        const val TREND_COUNT = 3

        const val EVENT_COUNT = 2
    }
}
