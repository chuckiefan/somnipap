package com.chuckiefan.somnipap.store

import com.chuckiefan.somnipap.core.device.DeviceInfo
import com.chuckiefan.somnipap.core.event.RespiratoryEvent
import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.ParsedFile
import com.chuckiefan.somnipap.core.inventory.SessionInventory
import com.chuckiefan.somnipap.core.inventory.TherapySession
import com.chuckiefan.somnipap.core.summary.SessionSummary
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.core.trend.TrendSeries
import com.chuckiefan.somnipap.store.api.sdk.SomniPapStore
import com.chuckiefan.somnipap.store.biz.bo.ImportAction
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 导入管道的幂等行为:首次落全量、重复导入跳过零重复、单夜按文件粒度合并、
 * 卡上滚出的旧文件数据留存、force 重扫幂等,以及归档布局。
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
        writeCardFiles(nights = 2)
        val store = SomniPapStore(dbPath, archiveDir)

        val report = store.import(cardRoot, inventoryOf(nights = 2))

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
        writeCardFiles(nights = 2)
        val store = SomniPapStore(dbPath, archiveDir)
        store.import(cardRoot, inventoryOf(nights = 2))

        val report = store.import(cardRoot, inventoryOf(nights = 2))

        assertThat(report.sessions.map { it.action }).containsOnly(ImportAction.SKIPPED)
        assertThat(scalarLong("SELECT COUNT(*) FROM session")).isEqualTo(2L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(12L)
        assertThat(scalarLong("SELECT COUNT(*) FROM respiratory_event")).isEqualTo(4L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_minute")).isEqualTo(2L)
        assertThat(scalarLong("SELECT COUNT(*) FROM source_file")).isEqualTo(5L)
    }

    @Test
    fun `新增文件时仅该夜刷新其余夜跳过`() {
        writeCardFiles(nights = 2)
        val store = SomniPapStore(dbPath, archiveDir)
        store.import(cardRoot, inventoryOf(nights = 2))
        /* 第一夜追加一份早间 PLD(正午之前,归属第一夜) */
        writeExtraPld(firstNight())

        val report = store.import(cardRoot, inventoryOf(nights = 2, withMorningPld = true))

        assertThat(report.sessions[0].action).isEqualTo(ImportAction.UPDATED)
        assertThat(report.sessions[1].action).isEqualTo(ImportAction.SKIPPED)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(15L)
    }

    @Test
    fun `卡上滚出的旧文件数据留存`() {
        writeCardFiles(nights = 2)
        val store = SomniPapStore(dbPath, archiveDir)
        store.import(cardRoot, inventoryOf(nights = 2))
        /* 卡继续滚动:第一夜的 PLD 被设备清除,只剩 EVE 与 STR 记录 */
        val report = store.import(cardRoot, inventoryOf(nights = 2, withoutFirstNightPld = true))

        assertThat(report.sessions[0].action).isEqualTo(ImportAction.UPDATED)
        assertThat(report.sessions[0].sampleRows).isEqualTo(6L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(12L)
    }

    @Test
    fun `force 重扫全部夜且结果幂等`() {
        writeCardFiles(nights = 2)
        val store = SomniPapStore(dbPath, archiveDir)
        store.import(cardRoot, inventoryOf(nights = 2))

        val report = store.import(cardRoot, inventoryOf(nights = 2), force = true)

        assertThat(report.sessions.map { it.action }).containsOnly(ImportAction.UPDATED)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(12L)
        assertThat(scalarLong("SELECT COUNT(*) FROM respiratory_event")).isEqualTo(4L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_minute")).isEqualTo(2L)
    }

    @Test
    fun `归档布局按序列号与治疗日展开`() {
        writeCardFiles(nights = 1)
        val store = SomniPapStore(dbPath, archiveDir)
        store.import(cardRoot, inventoryOf(nights = 1))

        val serialDir = archiveDir.resolve("SN-001")
        assertThat(serialDir.resolve("STR.edf")).exists()
        val nightDir = serialDir.resolve(firstNight().toString())
        assertThat(nightDir.resolve(fileName(pldPath(firstNight())))).exists()
        assertThat(nightDir.resolve(fileName(pldPath(firstNight())).replace(".edf", ".crc"))).exists()
        assertThat(nightDir.resolve(fileName(evePath(firstNight())))).exists()
    }

    /* ---- 夹具:合成清单与卡文件 ---- */

    private fun firstNight(): LocalDate = LocalDate.of(2026, 11, 30)

    /* 在临时卡目录写出各夜文件(内容随意,导入管道只做哈希与归档) */
    private fun writeCardFiles(nights: Int) {
        Files.createDirectories(cardRoot)
        Files.write(cardRoot.resolve("STR.edf"), "STR-${this::class.simpleName}".toByteArray())
        (0 until nights).forEach { n ->
            val date = firstNight().plusDays(n.toLong())
            val pld = pldPath(date)
            writeCardFile(pld, "PLD-$n")
            writeCardFile(evePath(date), "EVE-$n")
            Files.write(cardRoot.resolve(pld.replace(".edf", ".crc")), "crc".toByteArray())
        }
    }

    /* 追加一份早间 PLD 文件 */
    private fun writeExtraPld(date: LocalDate) {
        writeCardFile(morningPldPath(date), "PLD-morning")
    }

    /* 单文件写出(自动建目录) */
    private fun writeCardFile(relativePath: String, content: String) {
        val path = cardRoot.resolve(relativePath)
        Files.createDirectories(path.toAbsolutePath().parent)
        Files.write(path, content.toByteArray())
    }

    /* 全卡清单:nights 夜,每夜 PLD 6 样本 3 通道 + 事件 2 条 + 汇总 */
    private fun inventoryOf(nights: Int, withoutFirstNightPld: Boolean = false, withMorningPld: Boolean = false): CardInventory {
        val sessions =
            (0 until nights).map { n ->
                val date = firstNight().plusDays(n.toLong())
                val options =
                    NightOptions(
                        withoutPld = withoutFirstNightPld && n == 0,
                        withMorningPld = withMorningPld && n == 0,
                    )
                sessionOf(date, n, options)
            }
        return CardInventory(DeviceInfo("SN-001", "ResMed"), sessions, emptyList())
    }

    /* 单夜清单(选项经 bean 传入) */
    private fun sessionOf(date: LocalDate, nightIndex: Int, options: NightOptions): SessionInventory {
        val nightStart = date.atTime(21, 30, 5)
        val files = ArrayList<ParsedFile>()
        val trends = ArrayList<TrendSeries>()
        if (!options.withoutPld) {
            files += ParsedFile(pldPath(date), FileKind.PLD, nightStart, 6, true)
            trends += pldTrends(nightStart)
        }
        if (options.withMorningPld) {
            files += morningPldFile(date)
            trends += morningPldTrend(date)
        }
        files += ParsedFile(evePath(date), FileKind.EVE, nightStart, 2, true)
        return SessionInventory(
            session = TherapySession(date),
            files = files,
            summary = summaryOf(nightIndex),
            settings = null,
            trends = trends,
            events = eventsOf(nightStart),
            unknownLabels = emptyList(),
        )
    }

    /* PLD 通道序列:漏气、治疗压力、面罩压力 */
    private fun pldTrends(nightStart: LocalDateTime): List<TrendSeries> = listOf(
        TrendSeries(TrendChannel.LEAK, nightStart, 2.0, (0 until 6).map { 10.0 + it }),
        TrendSeries(TrendChannel.THERAPY_PRESSURE, nightStart, 2.0, (0 until 6).map { 8.0 + it }),
        TrendSeries(TrendChannel.MASK_PRESSURE, nightStart, 2.0, (0 until 6).map { 40.0 + it }),
    )

    /* 次日早间的 PLD 文件与序列(正午之前,归属当日治疗夜) */
    private fun morningPldFile(date: LocalDate): ParsedFile {
        val morning = date.plusDays(1).atTime(9, 15, 0)
        return ParsedFile(morningPldPath(date), FileKind.PLD, morning, 3, false)
    }

    private fun morningPldTrend(date: LocalDate): TrendSeries {
        val morning = date.plusDays(1).atTime(9, 15, 0)
        return TrendSeries(TrendChannel.LEAK, morning, 2.0, listOf(50.0, 51.0, 52.0))
    }

    /* 事件两条:阻塞型一小时后,低通气两小时后 */
    private fun eventsOf(nightStart: LocalDateTime): List<RespiratoryEvent> = listOf(
        RespiratoryEvent(RespiratoryEventType.OBSTRUCTIVE_APNEA, nightStart.plusHours(1), 15.0),
        RespiratoryEvent(RespiratoryEventType.HYPOPNEA, nightStart.plusHours(2), 10.0),
    )

    /* 单夜装配选项 */
    private data class NightOptions(val withoutPld: Boolean = false, val withMorningPld: Boolean = false)

    /* 单夜汇总:夜序号进入数值便于断言 */
    private fun summaryOf(nightIndex: Int): SessionSummary = SessionSummary(
        ahi = 4.5 + nightIndex,
        ai = 1.0,
        hi = 3.5,
        leakMedian = 0.2,
        leak95p = 0.3,
        leakMax = 0.5,
        pressureMedian = 8.0,
        pressure95p = 9.0,
        pressureMax = 10.0,
        tidalVolumeMedian = 450.0,
        minuteVentilationMedian = 6.0,
        maskOnMinutes = 420.0 + nightIndex,
    )

    /* 相对路径约定与合成卡命名一致 */
    private fun pldPath(date: LocalDate): String = "DATALOG/${date.toPlainDateDir()}/${date}_213005_PLD.edf"

    private fun evePath(date: LocalDate): String = "DATALOG/${date.toPlainDateDir()}/${date}_213005_EVE.edf"

    /* 次日早间的 PLD(正午之前,归属当日治疗夜) */
    private fun morningPldPath(date: LocalDate): String = "DATALOG/${date.plusDays(1).toPlainDateDir()}/${date.plusDays(1)}_091500_PLD.edf"

    private fun LocalDate.toPlainDateDir(): String = toString().replace("-", "")

    /* 相对路径取文件名 */
    private fun fileName(relativePath: String): String = relativePath.substringAfterLast('/')

    /* 标量查询:SQLite 对小整数返回 Integer,统一按 Number 转 Long */
    private fun scalarLong(sql: String): Long {
        val value = scalar(sql)
        return (value as Number).toLong()
    }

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
