package com.chuckiefan.somnipap.store.biz.wrapper

import com.chuckiefan.somnipap.store.biz.exceptions.StoreException
import org.flywaydb.core.Flyway
import org.flywaydb.core.api.FlywayException
import org.flywaydb.core.api.exception.FlywayValidateException
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException

/**
 * SQLite 数据库访问封装:连接打开、PRAGMA 设置与 Flyway 结构迁移。
 * 数据库属于本项目之外的外部系统,访问代码按约定收拢在 wrapper 包。
 */
class DatabaseWrapper(private val dbPath: Path) {
    /** JDBC 连接串(sqlite 驱动按路径建库) */
    private val url: String = "jdbc:sqlite:${dbPath.toAbsolutePath()}"

    /** 结构迁移建库;重复调用幂等(Flyway 按版本表跳过已执行的脚本) */
    fun migrate() {
        try {
            val parent = dbPath.toAbsolutePath().parent
            if (parent != null) {
                Files.createDirectories(parent)
            }
            Flyway
                .configure()
                .dataSource(url, null, null)
                .locations("classpath:db/migration")
                .load()
                .migrate()
        } catch (e: FlywayException) {
            val remedy = (e as? FlywayValidateException)?.let(::remedyFor).orEmpty()
            throw StoreException("数据库结构迁移失败: $dbPath: ${e.message}$remedy", e)
        } catch (e: SQLException) {
            throw StoreException("数据库结构迁移失败: $dbPath: ${e.message}", e)
        }
    }

    /** 打开数据库连接:写前日志、外键约束与忙等待超时在此设置,调用方负责关闭 */
    fun open(): Connection {
        try {
            val connection = DriverManager.getConnection(url)
            applyPragmas(connection)
            connection.autoCommit = false
            return connection
        } catch (e: SQLException) {
            throw StoreException("数据库连接打开失败: $dbPath: ${e.message}", e)
        }
    }

    /* 校验失败的修复路径:结构脚本与建库时不一致,还是程序版本低于建库版本 */
    private fun remedyFor(e: FlywayValidateException): String = if (e.message.orEmpty().contains("checksum mismatch", ignoreCase = true)) {
        ";结构脚本与建库时不一致:开发阶段的库删除后重新导入即可,库内有卡上已不保留的夜时先备份库文件"
    } else {
        ";程序版本低于建库版本,请升级程序后再试"
    }

    /* WAL 与外键约束让本地库读写互不阻塞;忙等待超时避免并发读时立刻报库忙 */
    private fun applyPragmas(connection: Connection) {
        connection.createStatement().use { statement ->
            statement.execute("PRAGMA journal_mode = WAL")
            statement.execute("PRAGMA foreign_keys = ON")
            statement.execute("PRAGMA busy_timeout = 5000")
        }
    }
}
