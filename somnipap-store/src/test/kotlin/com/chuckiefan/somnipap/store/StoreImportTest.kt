package com.chuckiefan.somnipap.store

import com.chuckiefan.somnipap.store.api.sdk.SomniPapStore
import com.chuckiefan.somnipap.store.biz.bo.ImportAction
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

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
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 2)
        val store = SomniPapStore(dbPath, archiveDir)

        val report = store.import(cardRoot, StoreCardFixtures.inventoryOf(nights = 2))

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
        val store = SomniPapStore(dbPath, archiveDir)
        store.import(cardRoot, StoreCardFixtures.inventoryOf(nights = 2))

        val report = store.import(cardRoot, StoreCardFixtures.inventoryOf(nights = 2))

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
        val store = SomniPapStore(dbPath, archiveDir)
        store.import(cardRoot, StoreCardFixtures.inventoryOf(nights = 2))
        StoreCardFixtures.writeMorningPld(cardRoot)

        val report = store.import(
            cardRoot,
            StoreCardFixtures.inventoryOf(nights = 2, StoreCardFixtures.InventoryOptions(withMorningPld = true)),
        )

        assertThat(report.sessions[0].action).isEqualTo(ImportAction.UPDATED)
        assertThat(report.sessions[1].action).isEqualTo(ImportAction.SKIPPED)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(15L)
    }

    @Test
    fun `卡上滚出的旧文件数据留存`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 2)
        val store = SomniPapStore(dbPath, archiveDir)
        store.import(cardRoot, StoreCardFixtures.inventoryOf(nights = 2))

        val report = store.import(
            cardRoot,
            StoreCardFixtures.inventoryOf(nights = 2, StoreCardFixtures.InventoryOptions(withoutFirstNightPld = true)),
        )

        assertThat(report.sessions[0].action).isEqualTo(ImportAction.UPDATED)
        assertThat(report.sessions[0].sampleRows).isEqualTo(6L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(12L)
    }

    @Test
    fun `force 重扫全部夜且结果幂等`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 2)
        val store = SomniPapStore(dbPath, archiveDir)
        store.import(cardRoot, StoreCardFixtures.inventoryOf(nights = 2))

        val report = store.import(cardRoot, StoreCardFixtures.inventoryOf(nights = 2), force = true)

        assertThat(report.sessions.map { it.action }).containsOnly(ImportAction.UPDATED)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_sample")).isEqualTo(12L)
        assertThat(scalarLong("SELECT COUNT(*) FROM respiratory_event")).isEqualTo(4L)
        assertThat(scalarLong("SELECT COUNT(*) FROM trend_minute")).isEqualTo(2L)
    }

    @Test
    fun `归档布局按序列号与治疗日展开`() {
        StoreCardFixtures.writeCardFiles(cardRoot, nights = 1)
        val store = SomniPapStore(dbPath, archiveDir)
        store.import(cardRoot, StoreCardFixtures.inventoryOf(nights = 1))

        val serialDir = archiveDir.resolve(StoreCardFixtures.SERIAL)
        assertThat(serialDir.resolve("STR.edf")).exists()
        val nightDir = serialDir.resolve(StoreCardFixtures.firstNight().toString())
        assertThat(nightDir.resolve(StoreCardFixtures.fileName(StoreCardFixtures.pldPath(StoreCardFixtures.firstNight())))).exists()
        assertThat(
            nightDir.resolve(StoreCardFixtures.fileName(StoreCardFixtures.pldPath(StoreCardFixtures.firstNight())).replace(".edf", ".crc")),
        ).exists()
        assertThat(nightDir.resolve(StoreCardFixtures.fileName(StoreCardFixtures.evePath(StoreCardFixtures.firstNight())))).exists()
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
