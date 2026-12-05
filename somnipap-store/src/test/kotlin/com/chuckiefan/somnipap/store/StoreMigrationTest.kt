package com.chuckiefan.somnipap.store

import com.chuckiefan.somnipap.store.api.sdk.SomniPapStore
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/** 门面构造即完成建库迁移:V1 全部表存在,重复打开幂等,归档目录就绪 */
class StoreMigrationTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `首次构造建出 V1 全部表且归档目录就绪`() {
        val db = tempDir.resolve("nested/somnipap.db")
        val archive = tempDir.resolve("archive")

        SomniPapStore(db, archive)

        assertThat(archive).exists()
        tableNames(db).let { tables ->
            EXPECTED_TABLES.forEach { assertThat(tables).contains(it) }
        }
    }

    @Test
    fun `重复构造幂等不报版本冲突`() {
        val db = tempDir.resolve("somnipap.db")
        val archive = tempDir.resolve("archive")

        SomniPapStore(db, archive)
        SomniPapStore(db, archive)

        assertThat(tableNames(db)).contains("flyway_schema_history")
    }

    /* 直接查 sqlite_master 校验表清单 */
    private fun tableNames(db: Path): List<String> {
        java.sql.DriverManager.getConnection("jdbc:sqlite:${db.toAbsolutePath()}").use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery("SELECT name FROM sqlite_master WHERE type = 'table'").use { resultSet ->
                    val names = ArrayList<String>()
                    while (resultSet.next()) {
                        names += resultSet.getString(1)
                    }
                    return names
                }
            }
        }
    }

    private companion object {
        val EXPECTED_TABLES =
            listOf(
                "device",
                "session",
                "source_file",
                "session_summary",
                "therapy_setting",
                "trend_sample",
                "trend_minute",
                "respiratory_event",
                "unknown_label",
            )
    }
}
