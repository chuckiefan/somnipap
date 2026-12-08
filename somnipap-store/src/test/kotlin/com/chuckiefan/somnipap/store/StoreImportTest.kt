package com.chuckiefan.somnipap.store

import com.chuckiefan.somnipap.core.device.DeviceInfo
import com.chuckiefan.somnipap.core.event.RespiratoryEvent
import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.ParsedFile
import com.chuckiefan.somnipap.core.inventory.SessionInventory
import com.chuckiefan.somnipap.core.inventory.TherapySession
import com.chuckiefan.somnipap.core.query.EventQuery
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.core.trend.TrendSeries
import com.chuckiefan.somnipap.store.api.sdk.SomniPapStore
import com.chuckiefan.somnipap.store.biz.bo.ImportAction
import com.chuckiefan.somnipap.store.biz.exceptions.StoreException
import com.chuckiefan.somnipap.store.biz.param.ImportParam
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 导入管道的幂等行为:首次落全量、重复导入跳过零重复、单夜按文件粒度合并、
 * 卡上滚出的旧文件数据留存、force 重扫幂等,以及归档布局;另覆盖走查修复的
 * 事件归属、夜起点变化、文件换夜、路径消毒与条数钳制。
 */
class StoreImportTest {
    @TempDir
    lateinit var tempDir: Path

    private val dbPath: Path
        get() = tempDir.resolve("somnipap.db")

    private val archiveDir: Path
        get() = tempDir.resolve("archive")

    private val cardRoot: Path
        get() = tempDir.resolve("card")

    @Test
    fun `首次导入落全量数据与分钟聚合`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 2)
        val store = SomniPapStore(dbPath)

        val report = store.import(importReq(StoreCardFixtures.inventoryOf(nights = 2)))

        assertThat(report.sessions).hasSize(2)
        assertThat(report.sessions.map { it.action }).containsOnly(ImportAction.IMPORTED)
        assertThat(scalarLong("SELECT COUNT(*) FROM session")).isEqualTo(2L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(12L)
        assertThat(scalarLong("SELECT COUNT(*) FROM respiratory_event")).isEqualTo(4L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_minute")).isEqualTo(2L)
        assertThat(scalarLong("SELECT COUNT(*) FROM session_summary")).isEqualTo(2L)
        assertThat(scalarLong("SELECT COUNT(*) FROM device")).isEqualTo(1L)
        assertThat(scalarDouble("SELECT ahi FROM session_summary ORDER BY session_id LIMIT 1")).isEqualTo(4.5)
    }

    @Test
    fun `重复导入跳过且零重复`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 2)
        val store = SomniPapStore(dbPath)
        store.import(importReq(StoreCardFixtures.inventoryOf(nights = 2)))

        val report = store.import(importReq(StoreCardFixtures.inventoryOf(nights = 2)))

        assertThat(report.sessions.map { it.action }).containsOnly(ImportAction.SKIPPED)
        assertThat(scalarLong("SELECT COUNT(*) FROM session")).isEqualTo(2L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(12L)
        assertThat(scalarLong("SELECT COUNT(*) FROM respiratory_event")).isEqualTo(4L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_minute")).isEqualTo(2L)
        assertThat(scalarLong("SELECT COUNT(*) FROM source_file")).isEqualTo(5L)
    }

    @Test
    fun `新增文件时仅该夜刷新其余夜跳过`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 2)
        val store = SomniPapStore(dbPath)
        store.import(importReq(StoreCardFixtures.inventoryOf(nights = 2)))
        StoreCardFixtures.writeMorningPld(cardRoot)

        val report =
            store.import(
                importReq(StoreCardFixtures.inventoryOf(nights = 2, StoreCardFixtures.InventoryOptions(withMorningPld = true))),
            )

        assertThat(report.sessions[0].action).isEqualTo(ImportAction.UPDATED)
        assertThat(report.sessions[1].action).isEqualTo(ImportAction.SKIPPED)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(15L)
    }

    @Test
    fun `卡上滚出的旧文件数据留存`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 2)
        val store = SomniPapStore(dbPath)
        store.import(importReq(StoreCardFixtures.inventoryOf(nights = 2)))

        val report =
            store.import(
                importReq(StoreCardFixtures.inventoryOf(nights = 2, StoreCardFixtures.InventoryOptions(withoutFirstNightPld = true))),
            )

        assertThat(report.sessions[0].action).isEqualTo(ImportAction.UPDATED)
        assertThat(report.sessions[0].sampleRows).isEqualTo(6L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(12L)
    }

    @Test
    fun `force 重扫全部夜且结果幂等`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 2)
        val store = SomniPapStore(dbPath)
        store.import(importReq(StoreCardFixtures.inventoryOf(nights = 2)))

        val report = store.import(importReq(StoreCardFixtures.inventoryOf(nights = 2), force = true))

        assertThat(report.sessions.map { it.action }).containsOnly(ImportAction.UPDATED)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(12L)
        assertThat(scalarLong("SELECT COUNT(*) FROM respiratory_event")).isEqualTo(4L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_minute")).isEqualTo(2L)
    }

    @Test
    fun `归档布局按序列号与治疗日展开`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 1)
        val store = SomniPapStore(dbPath)
        store.import(importReq(StoreCardFixtures.inventoryOf(nights = 1)))

        val serialDir = archiveDir.resolve(StoreCardFixtures.SERIAL)
        assertThat(serialDir.resolve("STR.edf")).exists()
        val nightDir = serialDir.resolve(StoreCardFixtures.firstNight().toString())
        assertThat(nightDir.resolve(StoreCardFixtures.fileName(StoreCardFixtures.pldPath(StoreCardFixtures.firstNight())))).exists()
        assertThat(
            nightDir.resolve(StoreCardFixtures.fileName(StoreCardFixtures.pldPath(StoreCardFixtures.firstNight())).replace(".edf", ".crc")),
        ).exists()
        assertThat(nightDir.resolve(StoreCardFixtures.fileName(StoreCardFixtures.evePath(StoreCardFixtures.firstNight())))).exists()
    }

    @Test
    fun `部分重写时留存标注文件窗口内的事件不重复`() {
        val night = StoreCardFixtures.firstNight()
        writeCardFile("STR.edf", "STR")
        writeCardFile(StoreCardFixtures.pldPath(night), "PLD")
        writeCardFile(evePath(night, 21, 30), "EVE-1")
        writeCardFile(evePath(night, 23, 0), "EVE-2")
        val store = SomniPapStore(dbPath)
        store.import(importReq(twoEveInventory(night, eve2Events = 1)))

        /* 第二轮只改 EVE-2(多一条事件),EVE-1 内容未变被保留 */
        writeCardFile(evePath(night, 23, 0), "EVE-2-changed")
        store.import(importReq(twoEveInventory(night, eve2Events = 2)))

        /* 留存窗口(21:30 锚点)的事件不得被错挂到重写的 EVE-2 上再次插入 */
        assertThat(scalarLong("SELECT COUNT(*) FROM respiratory_event")).isEqualTo(3L)
        assertThat(
            scalarLong("SELECT COUNT(*) FROM (SELECT DISTINCT session_id, file_id, offset_s, type FROM respiratory_event)"),
        ).isEqualTo(3L)
    }

    @Test
    fun `夜起点前移后全夜按新基准重写`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 1)
        val store = SomniPapStore(dbPath)
        store.import(importReq(StoreCardFixtures.inventoryOf(nights = 1)))

        /* 补入更早开始的 PLD(21:00),夜起点从 21:30 前移到 21:00 */
        val night = StoreCardFixtures.firstNight()
        val earlyPath = earlyPldPath(night)
        writeCardFile(earlyPath, "PLD-early")
        val options = StoreCardFixtures.InventoryOptions()
        val inventory = StoreCardFixtures.inventoryOf(nights = 1, options)
        val base = inventory.sessions[0]
        val early = ParsedFile(earlyPath, FileKind.PLD, night.atTime(21, 0, 0), 6, false)
        store.import(
            importReq(inventory.copy(sessions = listOf(base.copy(files = base.files + early, trends = base.trends + earlyTrends(night))))),
        )

        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(12L)
        /* 21:00 基准:新文件样本从 0 秒起,旧文件样本整体后移 1800 秒 */
        assertThat(scalarLong("SELECT MIN(offset_s) FROM trend_sample")).isEqualTo(0L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample WHERE offset_s < 1800")).isEqualTo(6L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample WHERE offset_s >= 1800")).isEqualTo(6L)
        /* 事件偏移同步按新基准:22:30:05 的事件 = 5405 秒 */
        assertThat(scalarLong("SELECT DISTINCT offset_s FROM respiratory_event WHERE type = 'OBSTRUCTIVE_APNEA'")).isEqualTo(5405L)
    }

    @Test
    fun `数据文件全部滚出后夜起点保持且事件仍可查`() {
        val night = StoreCardFixtures.firstNight()
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 1)
        val store = SomniPapStore(dbPath)
        store.import(importReq(StoreCardFixtures.inventoryOf(nights = 1)))

        /* 一个月后:该夜的 PLD/EVE 已被设备清除(事件随标注文件一并消失),STR 仍有这一日的记录 */
        val inventory = StoreCardFixtures.inventoryOf(nights = 1)
        val strOnly = inventory.sessions[0].let { it.copy(files = emptyList(), trends = emptyList(), events = emptyList()) }
        store.import(importReq(inventory.copy(sessions = listOf(strOnly))))

        val detail = requireNotNull(store.query().sessionDetail(night))
        assertThat(detail.startAt).isEqualTo(night.atTime(21, 30, 5))
        val page = store.query().events(EventQuery(night, null, 10))
        assertThat(page.events.map { it.occurredAt }).containsExactly(night.atTime(22, 30, 5), night.atTime(23, 30, 5))
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(6L)
    }

    @Test
    fun `夜终点取样本覆盖的最晚时刻而非最后一个事件`() {
        val night = StoreCardFixtures.firstNight()
        /* 21:30:00 起每 2 秒一个样本,4000 个样本覆盖到 23:43:20,晚于最后一条事件(23:30) */
        val pld = PldSpec(dataPath(night, "PLD", EVE_START), night.atTime(EVE_START), samples = 4000)
        val eve = eveFile(night)
        writeCardFile("STR.edf", "STR")
        listOf(pld.path, eve.path).forEach { writeCardFile(it, it) }
        SomniPapStore(dbPath).import(importReq(nightInventory(night, listOf(pld))))

        val detail = requireNotNull(SomniPapStore(dbPath).query().sessionDetail(night))

        assertThat(detail.endAt).isEqualTo(night.atTime(23, 43, 20))
    }

    @Test
    fun `亚秒采样间隔的序列终点保留完整时长`() {
        val night = StoreCardFixtures.firstNight()
        val start = night.atTime(21, 30, 0)
        val pldFile = dataPath(night, "PLD", LocalTime.of(21, 30, 0))
        val brpFile = dataPath(night, "BRP", LocalTime.of(21, 30, 0))
        writeCardFile("STR.edf", "STR")
        writeCardFile(pldFile, "PLD")
        writeCardFile(brpFile, "BRP")
        /* 25 Hz 的 BRP 序列 1500 个样本覆盖整 60 秒,晚于 PLD 漏气序列的 6 秒;BRP 只登记不落样本 */
        val leak = TrendSeries(TrendChannel.LEAK, start, 2.0, 3, pldFile)
        val therapy = TrendSeries(TrendChannel.THERAPY_PRESSURE, start, 0.04, 1500, brpFile)
        StoreCardFixtures.registerSamples(leak, listOf(10.0, 11.0, 12.0))
        val session =
            SessionInventory(
                session = TherapySession(night),
                files = listOf(ParsedFile(pldFile, FileKind.PLD, start, 3, false), ParsedFile(brpFile, FileKind.BRP, start, 1, false)),
                summary = null,
                settings = null,
                trends = listOf(leak, therapy),
                events = emptyList(),
                unknownLabels = emptyList(),
            )
        val inventory = CardInventory(DeviceInfo(StoreCardFixtures.SERIAL, "ResMed"), listOf(session), emptyList())
        SomniPapStore(dbPath).import(importReq(inventory))

        assertThat(requireNotNull(SomniPapStore(dbPath).query().sessionDetail(night)).endAt).isEqualTo(start.plusMinutes(1))
    }

    @Test
    fun `夜终点取最晚事件的时刻`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 1)
        val store = SomniPapStore(dbPath)
        store.import(importReq(StoreCardFixtures.inventoryOf(nights = 1)))

        /* 样本只覆盖到 21:30:17,两条事件在 22:30:05 与 23:30:05:终点取最晚的事件 */
        assertThat(requireNotNull(store.query().sessionDetail(StoreCardFixtures.firstNight())).endAt)
            .isEqualTo(StoreCardFixtures.firstNight().atTime(23, 30, 5))
    }

    @Test
    fun `最早的文件滚出后夜起点不变`() {
        val night = StoreCardFixtures.firstNight()
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 1)
        StoreCardFixtures.writeMorningPld(cardRoot)
        val store = SomniPapStore(dbPath)
        store.import(importReq(StoreCardFixtures.inventoryOf(nights = 1, StoreCardFixtures.InventoryOptions(withMorningPld = true))))

        /* 次日早间的文件还在卡上,前一晚的文件已滚出:它入库的样本行继续留存 */
        val report =
            store.import(
                importReq(
                    StoreCardFixtures.inventoryOf(
                        nights = 1,
                        StoreCardFixtures.InventoryOptions(withoutFirstNightPld = true, withMorningPld = true),
                    ),
                ),
            )

        assertThat(report.sessions[0].action).isEqualTo(ImportAction.UPDATED)
        assertThat(requireNotNull(store.query().sessionDetail(night)).startAt).isEqualTo(night.atTime(21, 30, 5))
        /* 次日 09:15:00 的样本相对 21:30:05 从 42295 秒起;滚出文件的样本仍从 0 秒起 */
        assertThat(scalarLong("SELECT MIN(offset_s) FROM trend_sample")).isEqualTo(0L)
        assertThat(scalarLong("SELECT MAX(offset_s) FROM trend_sample")).isEqualTo(42299L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(9L)
    }

    @Test
    fun `夜起点前移时滚出卡外的留存行同步平移`() {
        val night = StoreCardFixtures.firstNight()
        writeCardFile("STR.edf", "STR")
        val base = PldSpec(dataPath(night, "PLD", LocalTime.of(21, 30, 0)), night.atTime(21, 30, 0))
        val later = PldSpec(dataPath(night, "PLD", LocalTime.of(22, 0, 0)), night.atTime(22, 0, 0))
        val earlier = PldSpec(dataPath(night, "PLD", LocalTime.of(21, 29, 58)), night.atTime(21, 29, 58))
        val eve = eveFile(night)
        listOf(base.path, later.path, earlier.path, eve.path).forEach { writeCardFile(it, it) }
        val store = SomniPapStore(dbPath)
        store.import(importReq(nightInventory(night, listOf(base, later))))

        /* 从旧卡快照补入早 2 秒开始的文件;22:00 的文件与标注文件此时已不在卡上 */
        store.import(importReq(nightInventory(night, listOf(earlier, base), withEve = false)))

        assertThat(requireNotNull(store.query().sessionDetail(night)).startAt).isEqualTo(night.atTime(21, 29, 58))
        assertThat(minOffsetOf(later.path)).isEqualTo(1802L)
        assertThat(minOffsetOf(base.path)).isEqualTo(2L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(18L)
        /* 滚出卡外的标注文件留下的事件行同样平移:22:30:00 的事件 = 3602 秒 */
        assertThat(scalarLong("SELECT MIN(offset_s) FROM respiratory_event")).isEqualTo(3602L)
    }

    @Test
    fun `同秒同类事件不阻塞导入`() {
        val night = StoreCardFixtures.firstNight()
        writeCardFile("STR.edf", "STR")
        writeCardFile(dataPath(night, "EVE", EVE_START), "EVE")
        val inventory = nightInventory(night, emptyList())
        val session = inventory.sessions[0]
        val twin = RespiratoryEvent(RespiratoryEventType.HYPOPNEA, night.atTime(22, 30, 0), 5.0, dataPath(night, "EVE", EVE_START))
        val store = SomniPapStore(dbPath)

        /* 清单里出现同秒同类的两条事件(重复标注或亚秒截断都可能造成):照常入库,不让整卡导入失败 */
        store.import(importReq(inventory.copy(sessions = listOf(session.copy(events = session.events + twin)))))

        assertThat(scalarLong("SELECT COUNT(*) FROM respiratory_event")).isEqualTo(3L)
    }

    @Test
    fun `文件换夜归属时登记行搬移且原夜聚合重建`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 1)
        val store = SomniPapStore(dbPath)
        store.import(importReq(StoreCardFixtures.inventoryOf(nights = 1)))

        /* 同一文件路径改归次日夜(正午切分边界变化的模拟) */
        val inventory = StoreCardFixtures.inventoryOf(nights = 1)
        val base = inventory.sessions[0]
        val moved =
            base.copy(session = TherapySession(StoreCardFixtures.firstNight().plusDays(1)), unknownLabels = emptyList())
        store.import(importReq(inventory.copy(sessions = listOf(moved))))

        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample WHERE session_id = (SELECT id FROM session ORDER BY id LIMIT 1)"))
            .isEqualTo(0L)
        assertThat(
            scalarLong("SELECT COUNT(*) FROM trend_sample WHERE session_id = (SELECT id FROM session ORDER BY id DESC LIMIT 1)"),
        ).isEqualTo(6L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_minute WHERE session_id = (SELECT id FROM session ORDER BY id LIMIT 1)"))
            .isEqualTo(0L)
        assertThat(
            scalarLong("SELECT COUNT(*) FROM source_file WHERE session_id = (SELECT id FROM session ORDER BY id DESC LIMIT 1)"),
        ).isEqualTo(2L)
    }

    @Test
    fun `序列号与越界路径拒绝导入`() {
        val store = SomniPapStore(dbPath)

        /* 序列号会进入归档目录名,白名单外的拒绝 */
        assertThatThrownBy {
            store.import(importReq(CardInventory(DeviceInfo("../evil", "ResMed"), emptyList(), emptyList())))
        }.isInstanceOf(StoreException::class.java)

        /* 相对路径不得越出卡根目录 */
        assertThatThrownBy {
            store.import(importReq(singleFileInventory("../outside.edf")))
        }.isInstanceOf(StoreException::class.java)

        /* 绝对路径拒绝 */
        assertThatThrownBy {
            store.import(importReq(singleFileInventory("/etc/passwd")))
        }.isInstanceOf(StoreException::class.java)
    }

    @Test
    fun `空路径与等价路径的清单拒绝导入`() {
        val store = SomniPapStore(dbPath)

        /* 空白路径与化简后为空的路径都拒绝(否则会落到卡根目录上) */
        assertThatThrownBy { store.import(importReq(singleFileInventory(" "))) }
            .isInstanceOf(StoreException::class.java)
            .hasMessageContaining("为空")
        assertThatThrownBy { store.import(importReq(singleFileInventory("x/.."))) }
            .isInstanceOf(StoreException::class.java)
            .hasMessageContaining("为空")

        /* 同一夜两个文件规范化后是同一路径 */
        val base = singleFileInventory("DATALOG/a.edf")
        val session = base.sessions[0]
        val twin = session.files[0].copy(path = "DATALOG/./a.edf")
        assertThatThrownBy {
            store.import(importReq(base.copy(sessions = listOf(session.copy(files = session.files + twin)))))
        }
            .isInstanceOf(StoreException::class.java)
            .hasMessageContaining("出现多次")
    }

    @Test
    fun `夜文件与卡级 STR 登记同路径时拒绝导入且不落库`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 1)
        val store = SomniPapStore(dbPath)
        val session = StoreCardFixtures.inventoryOf(nights = 1).sessions[0]

        /* 清单自相矛盾:一枚趋势文件登记在卡级 STR 的路径上 */
        val stranger = session.files.first { it.kind == FileKind.PLD }.copy(path = "STR.edf")
        val contradictory = CardInventory(
            DeviceInfo(StoreCardFixtures.SERIAL, "ResMed"),
            listOf(
                session.copy(
                    files =
                    session.files + stranger,
                ),
            ),
            emptyList(),
        )
        assertThatThrownBy { store.import(importReq(contradictory)) }
            .isInstanceOf(StoreException::class.java)
            .hasMessageContaining("卡级 STR")

        /* 整卡回滚:STR 登记与夜数据都不留下 */
        assertThat(scalarLong("SELECT COUNT(*) FROM source_file")).isZero()
        assertThat(scalarLong("SELECT COUNT(*) FROM session")).isZero()
    }

    @Test
    fun `BRP 的治疗压力序列不混入 PLD 的样本行`() {
        val night = StoreCardFixtures.firstNight()
        writeCardFile("STR.edf", "STR")
        val start = night.atTime(21, 30, 0)
        val pldFile = dataPath(night, "PLD", LocalTime.of(21, 30, 0))
        val brpFile = dataPath(night, "BRP", LocalTime.of(21, 30, 0))
        writeCardFile(pldFile, "PLD")
        writeCardFile(brpFile, "BRP")
        val session =
            SessionInventory(
                session = TherapySession(night),
                files = listOf(ParsedFile(pldFile, FileKind.PLD, start, 3, false), ParsedFile(brpFile, FileKind.BRP, start, 10, false)),
                summary = null,
                settings = null,
                trends = sameStartTrends(start, pldFile, brpFile),
                events = emptyList(),
                unknownLabels = emptyList(),
            )
        val inventory = CardInventory(DeviceInfo(StoreCardFixtures.SERIAL, "ResMed"), listOf(session), emptyList())
        SomniPapStore(dbPath).import(importReq(inventory))

        /* 治疗压力属于同起始时刻(真实卡如此)的 BRP:只随其文件登记,不落进 PLD 的样本行 */
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(3L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample WHERE pressure_cmh2o IS NOT NULL")).isZero()
    }

    /* 同起始时刻的 PLD 漏气序列与 BRP 治疗压力序列(等时刻关联会把后者混进 PLD 的样本行) */
    private fun sameStartTrends(start: LocalDateTime, pldFile: String, brpFile: String): List<TrendSeries> {
        val leak = TrendSeries(TrendChannel.LEAK, start, 2.0, 3, pldFile)
        val therapy = TrendSeries(TrendChannel.THERAPY_PRESSURE, start, 0.04, 10, brpFile)
        StoreCardFixtures.registerSamples(leak, listOf(10.0, 11.0, 12.0))
        StoreCardFixtures.registerSamples(therapy, (0 until 10).map { 8.0 + it / 100.0 })
        return listOf(leak, therapy)
    }

    /* 缺失样本的加载返回:第 2 个样本缺失(null),其后的样本保持自己的序号;其余序列读出空 */
    private fun samplesOverride(series: TrendSeries, pldFile: String): List<Double?> =
        if (series.sourcePath == pldFile) listOf(10.0, null, 12.0) else emptyList()

    @Test
    fun `缺失样本不落库且不影响其后样本的偏移`() {
        val night = StoreCardFixtures.firstNight()
        writeCardFile("STR.edf", "STR")
        val start = night.atTime(21, 30, 0)
        val pldFile = dataPath(night, "PLD", LocalTime.of(21, 30, 0))
        writeCardFile(pldFile, "PLD")
        val session =
            SessionInventory(
                session = TherapySession(night),
                files = listOf(ParsedFile(pldFile, FileKind.PLD, start, 3, false)),
                summary = null,
                settings = null,
                trends = listOf(TrendSeries(TrendChannel.LEAK, start, 2.0, 3, pldFile)),
                events = emptyList(),
                unknownLabels = emptyList(),
            )
        val inventory = CardInventory(DeviceInfo(StoreCardFixtures.SERIAL, "ResMed"), listOf(session), emptyList())
        /* 加载函数按清单描述现读:第 2 个样本缺失(null),其后的样本保持自己的序号 */
        val loader: (TrendSeries) -> List<Double?> = { series -> samplesOverride(series, pldFile) }
        SomniPapStore(dbPath).import(importReq(inventory, loader = loader))

        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(2L)
        assertThat(scalarLong("SELECT MIN(offset_s) FROM trend_sample")).isEqualTo(0L)
        assertThat(scalarLong("SELECT MAX(offset_s) FROM trend_sample")).isEqualTo(4L)
        assertThat(scalarDouble("SELECT leak_l_min FROM trend_sample WHERE offset_s = 0")).isEqualTo(10.0)
        assertThat(scalarDouble("SELECT leak_l_min FROM trend_sample WHERE offset_s = 4")).isEqualTo(12.0)
    }

    @Test
    fun `来源文件不在该夜文件清单里时拒绝导入`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 1)
        val inventory = StoreCardFixtures.inventoryOf(nights = 1)
        val base = inventory.sessions[0]
        /* 清单外的一条序列:来源路径不在该夜的文件清单里(适配层错位时的形态) */
        val stranger = TrendSeries(TrendChannel.LEAK, base.trends[0].startedAt, 2.0, 3, "DATALOG/ghost.edf")
        val session = base.copy(trends = listOf(stranger) + base.trends)
        val store = SomniPapStore(dbPath)

        assertThatThrownBy {
            store.import(importReq(inventory.copy(sessions = listOf(session))))
        }
            .isInstanceOf(StoreException::class.java)
            .hasMessageStartingWith("趋势或事件的来源文件不在该夜的文件清单里")

        /* 事务回滚:该夜没有留下任何行 */
        assertThat(scalarLong("SELECT COUNT(*) FROM session")).isZero()
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isZero()
    }

    @Test
    fun `空白来源路径的趋势序列按清单外来源拒绝导入`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 1)
        val inventory = StoreCardFixtures.inventoryOf(nights = 1)
        val base = inventory.sessions[0]
        /* 来源路径空白的序列:默认值不再存在,空白只能是适配层显式传入,按清单外来源拒绝 */
        val session = base.copy(trends = base.trends.map { it.copy(sourcePath = "") })
        val store = SomniPapStore(dbPath)

        assertThatThrownBy {
            store.import(importReq(inventory.copy(sessions = listOf(session))))
        }
            .isInstanceOf(StoreException::class.java)
            .hasMessageStartingWith("趋势或事件的来源文件不在该夜的文件清单里: ")

        /* 事务回滚:该夜没有留下任何行 */
        assertThat(scalarLong("SELECT COUNT(*) FROM session")).isZero()
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isZero()
    }

    @Test
    fun `标注文件只登记不落样本`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 1)
        val store = SomniPapStore(dbPath)
        store.import(importReq(StoreCardFixtures.inventoryOf(nights = 1)))

        /* EVE 与 PLD 同起始时刻(真实卡如此),登记行的通道与采样率仍只来自本文件的序列 */
        assertThat(scalarLong("SELECT COUNT(*) FROM source_file WHERE kind = 'EVE' AND channels IS NULL AND sample_rate_hz IS NULL"))
            .isEqualTo(1L)
    }

    @Test
    fun `卡内符号链接指向卡外时拒绝导入`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 1)
        val outside = Files.writeString(tempDir.resolve("outside.txt"), "outside")
        val linked = cardRoot.resolve(StoreCardFixtures.pldPath(StoreCardFixtures.firstNight()))
        Files.delete(linked)
        Files.createSymbolicLink(linked, outside)
        val store = SomniPapStore(dbPath)

        assertThatThrownBy { store.import(importReq(StoreCardFixtures.inventoryOf(nights = 1))) }
            .isInstanceOf(StoreException::class.java)
            .hasMessageContaining("越界")

        /* 卡外文件没有被复制进归档 */
        val archived = if (Files.exists(archiveDir)) {
            Files.walk(archiveDir).filter { Files.isRegularFile(it) }.toList()
        } else {
            emptyList()
        }
        assertThat(archived.none { Files.readString(it) == "outside" }).isTrue()
    }

    @Test
    fun `负数条数钳制为零不放大也不崩溃`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 1)
        val store = SomniPapStore(dbPath)
        store.import(importReq(StoreCardFixtures.inventoryOf(nights = 1)))
        val query = store.query()

        assertThat(query.listSessions(null, null, -1)).isEmpty()
        val page = query.events(EventQuery(StoreCardFixtures.firstNight(), null, -1))
        assertThat(page.total).isEqualTo(2)
        assertThat(page.events).isEmpty()
        assertThat(page.truncated).isTrue()
    }

    /* 全卡导入请求:卡根、归档目录与夹具样本加载函数统一在此给出 */
    private fun importReq(
        inventory: CardInventory,
        force: Boolean = false,
        loader: (TrendSeries) -> List<Double?> = StoreCardFixtures::sampleLoader,
    ): ImportParam = ImportParam(cardRoot, inventory, archiveDir, force, loader)

    /* 两个 EVE 标注文件的单夜清单:第一段一条事件,第二段按 eve2Events 条 */
    private fun twoEveInventory(night: LocalDate, eve2Events: Int): CardInventory {
        val start = night.atTime(21, 30, 5)
        val secondStart = night.atTime(23, 0, 5)
        val events =
            ArrayList<RespiratoryEvent>()
        events += RespiratoryEvent(RespiratoryEventType.OBSTRUCTIVE_APNEA, night.atTime(22, 30, 5), 15.0, evePath(night, 21, 30))
        repeat(eve2Events) { index ->
            events += RespiratoryEvent(RespiratoryEventType.HYPOPNEA, secondStart.plusMinutes(30L + index), 10.0, evePath(night, 23, 0))
        }
        val files =
            listOf(
                ParsedFile(StoreCardFixtures.pldPath(night), FileKind.PLD, start, 6, true),
                ParsedFile(evePath(night, 21, 30), FileKind.EVE, start, 1, true),
                ParsedFile(evePath(night, 23, 0), FileKind.EVE, secondStart, eve2Events, true),
            )
        val pldPath = StoreCardFixtures.pldPath(night)
        val session =
            SessionInventory(
                session = TherapySession(night),
                files = files,
                summary = null,
                settings = null,
                trends = listOf(registeredLeak(start, pldPath)),
                events = events,
                unknownLabels = emptyList(),
            )
        return CardInventory(DeviceInfo(StoreCardFixtures.SERIAL, "ResMed"), listOf(session), emptyList())
    }

    /* 21:30:05 起始的漏气序列,样本值与夹具清单的登记一致 */
    private fun registeredLeak(start: LocalDateTime, pldPath: String): TrendSeries {
        val leak = TrendSeries(TrendChannel.LEAK, start, 2.0, 6, pldPath)
        StoreCardFixtures.registerSamples(leak, (0 until 6).map { 10.0 + it })
        return leak
    }

    /* 单文件单夜清单(路径消毒负例用,文件内容不会被读取) */
    private fun singleFileInventory(path: String): CardInventory {
        val session =
            SessionInventory(
                session = TherapySession(StoreCardFixtures.firstNight()),
                files = listOf(ParsedFile(path, FileKind.PLD, StoreCardFixtures.firstNight().atTime(21, 30, 5), 6, false)),
                summary = null,
                settings = null,
                trends = emptyList(),
                events = emptyList(),
                unknownLabels = emptyList(),
            )
        return CardInventory(DeviceInfo(StoreCardFixtures.SERIAL, "ResMed"), listOf(session), emptyList())
    }

    /* 卡上相对路径:DATALOG/<日期目录>/<日期>_<时分秒>_<类型>.edf */
    private fun dataPath(date: LocalDate, kind: String, time: LocalTime): String =
        "DATALOG/${date.toPlainDateDir()}/${date}_%02d%02d%02d_$kind.edf".format(time.hour, time.minute, time.second)

    /* 卡上相对路径:EVE 文件(秒位固定为 05) */
    private fun evePath(date: LocalDate, hour: Int, minute: Int): String = dataPath(date, "EVE", LocalTime.of(hour, minute, 5))

    /* 卡上相对路径:更早开始的 PLD(21:00) */
    private fun earlyPldPath(date: LocalDate): String = dataPath(date, "PLD", LocalTime.of(21, 0, 5))

    /* 按文件取最小偏移 */
    private fun minOffsetOf(relativePath: String): Long = scalarLong(
        "SELECT MIN(offset_s) FROM trend_sample " +
            "WHERE file_id = (SELECT id FROM source_file WHERE relative_path = '$relativePath')",
    )

    /* 单个 PLD 文件在清单里的形态 */
    private data class PldSpec(val path: String, val startedAt: LocalDateTime, val samples: Int = 6)

    /* 单夜清单:每个 PLD 一条漏气序列;withEve 时带一枚 21:30 的标注文件 */
    private fun nightInventory(night: LocalDate, plds: List<PldSpec>, withEve: Boolean = true): CardInventory {
        val files = plds.map { ParsedFile(it.path, FileKind.PLD, it.startedAt, it.samples, false) }
        val trends = plds.mapIndexed { index, pld -> leakSeries(index, pld) }
        val session =
            SessionInventory(
                session = TherapySession(night),
                files = if (withEve) files + eveFile(night) else files,
                summary = null,
                settings = null,
                trends = trends,
                events = if (withEve) nightEvents(night) else emptyList(),
                unknownLabels = emptyList(),
            )
        return CardInventory(DeviceInfo(StoreCardFixtures.SERIAL, "ResMed"), listOf(session), emptyList())
    }

    /* 标注文件:21:30:00 开始,带两条事件 */
    private fun eveFile(night: LocalDate): ParsedFile {
        val startedAt = night.atTime(EVE_START)
        return ParsedFile(dataPath(night, "EVE", EVE_START), FileKind.EVE, startedAt, 2, false)
    }

    /* PLD 的漏气序列(样本值带文件序号,便于区分来源;来源路径为所属文件,样本值登记进夹具样本表) */
    private fun leakSeries(index: Int, pld: PldSpec): TrendSeries {
        val series = TrendSeries(TrendChannel.LEAK, pld.startedAt, 2.0, pld.samples.toLong(), pld.path)
        StoreCardFixtures.registerSamples(series, (0 until pld.samples).map { 10.0 * (index + 1) + it })
        return series
    }

    /* 夜内两条事件:22:30 阻塞型暂停、23:30 低通气(来源路径为所属标注文件) */
    private fun nightEvents(night: LocalDate): List<RespiratoryEvent> = listOf(
        RespiratoryEvent(RespiratoryEventType.OBSTRUCTIVE_APNEA, night.atTime(22, 30, 0), 15.0, dataPath(night, "EVE", EVE_START)),
        RespiratoryEvent(RespiratoryEventType.HYPOPNEA, night.atTime(23, 30, 0), 10.0, dataPath(night, "EVE", EVE_START)),
    )

    /* 更早 PLD 的趋势序列(来源路径为所属文件,样本值登记进夹具样本表) */
    private fun earlyTrends(date: LocalDate): TrendSeries {
        val series = TrendSeries(TrendChannel.LEAK, date.atTime(21, 0, 0), 2.0, 6, earlyPldPath(date))
        StoreCardFixtures.registerSamples(series, (0 until 6).map { 20.0 + it })
        return series
    }

    /* 卡上写单文件(自动建目录) */
    private fun writeCardFile(relativePath: String, content: String) {
        val path = cardRoot.resolve(relativePath)
        Files.createDirectories(path.toAbsolutePath().parent)
        Files.write(path, content.toByteArray())
    }

    private fun LocalDate.toPlainDateDir(): String = toString().replace("-", "")

    private companion object {
        /* 标注文件的开始时刻 */
        val EVE_START: LocalTime = LocalTime.of(21, 30)
    }

    /* 标量查询:SQLite 对小整数返回 Integer,统一按 Number 转 Long */
    private fun scalarLong(sql: String): Long = (scalar(sql) as Number).toLong()

    /* 标量查询(浮点) */
    private fun scalarDouble(sql: String): Double = (scalar(sql) as Number).toDouble()

    /* 标量取值 */
    private fun scalar(sql: String): Any {
        val url = "jdbc:sqlite:${dbPath.toAbsolutePath()}"
        return java.sql.DriverManager.getConnection(url).use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery(sql).use { rs ->
                    rs.next()
                    rs.getObject(1)
                }
            }
        }
    }
}
