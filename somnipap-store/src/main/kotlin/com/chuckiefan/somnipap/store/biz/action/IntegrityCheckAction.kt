package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.store.biz.translateSql
import java.sql.Connection
import java.sql.SQLException

/** 数据库完整性检查(doctor 的体检项):SQLite 结构快速检查 + 外键一致;返回问题清单,空表示通过 */
class IntegrityCheckAction {
    /** 执行检查,最多回报 [limit] 条问题 */
    fun check(conn: Connection, limit: Int = MAX_ISSUES): List<String> = try {
        structureIssues(conn, limit) + foreignKeyIssues(conn, limit)
    } catch (e: SQLException) {
        throw translateSql("完整性检查", e)
    }

    /* 结构快速检查:库完好时返回单行 ok,否则每行一个问题 */
    private fun structureIssues(conn: Connection, limit: Int): List<String> = conn.prepareStatement("PRAGMA quick_check").use { statement ->
        statement.executeQuery().use { rs ->
            val issues = ArrayList<String>()
            while (rs.next() && issues.size < limit) {
                val message = rs.getString(1)
                if (message != "ok") {
                    issues += message
                }
            }
            issues
        }
    }

    /* 外键一致:每个违例一行(子表、行号、父表) */
    private fun foreignKeyIssues(conn: Connection, limit: Int): List<String> =
        conn.prepareStatement("PRAGMA foreign_key_check").use { statement ->
            statement.executeQuery().use { rs ->
                val issues = ArrayList<String>()
                while (rs.next() && issues.size < limit) {
                    issues += "外键违例:${rs.getString("table")}(行 ${rs.getLong("rowid")})引用 ${rs.getString("parent")}"
                }
                issues
            }
        }

    private companion object {
        const val MAX_ISSUES = 20
    }
}
