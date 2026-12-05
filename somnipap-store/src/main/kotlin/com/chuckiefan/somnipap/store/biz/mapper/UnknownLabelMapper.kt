package com.chuckiefan.somnipap.store.biz.mapper

import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.store.biz.domain.UnknownLabelDomain
import com.chuckiefan.somnipap.store.biz.getDateTime
import com.chuckiefan.somnipap.store.biz.setDateTime
import com.chuckiefan.somnipap.store.biz.translateSql
import java.sql.Connection
import java.sql.SQLException

/** unknown_label 表访问 */
class UnknownLabelMapper {
    /** 按来源文件删除(单文件标签替换) */
    fun deleteBySource(conn: Connection, sessionId: Long, sourcePath: String) {
        try {
            conn.prepareStatement("DELETE FROM unknown_label WHERE session_id = ? AND source_path = ?").use { statement ->
                statement.setLong(1, sessionId)
                statement.setString(2, sourcePath)
                statement.executeUpdate()
            }
        } catch (e: SQLException) {
            throw translateSql("unknown_label 按文件删除", e)
        }
    }

    /** 按夜统计未识别标签数 */
    fun countBySession(conn: Connection, sessionId: Long): Long {
        try {
            conn.prepareStatement("SELECT COUNT(*) FROM unknown_label WHERE session_id = ?").use { statement ->
                statement.setLong(1, sessionId)
                statement.executeQuery().use { rs ->
                    rs.next()
                    return rs.getLong(1)
                }
            }
        } catch (e: SQLException) {
            throw translateSql("unknown_label 计数", e)
        }
    }

    /** 全表列出(标签按夜与文件排序,doctor 报告使用) */
    fun listAll(conn: Connection): List<UnknownLabelDomain> {
        val sql =
            "SELECT session_id, source_path, kind, signal_index, label, first_seen_at " +
                "FROM unknown_label ORDER BY session_id, source_path, kind, signal_index, label"
        try {
            conn.prepareStatement(sql).use { statement ->
                statement.executeQuery().use { rs ->
                    val rows = ArrayList<UnknownLabelDomain>()
                    while (rs.next()) {
                        rows +=
                            UnknownLabelDomain(
                                sessionId = rs.getLong("session_id"),
                                sourcePath = rs.getString("source_path"),
                                kind = UnknownLabelKind.valueOf(rs.getString("kind")),
                                signalIndex = rs.getInt("signal_index"),
                                label = rs.getString("label"),
                                firstSeenAt = rs.getDateTime("first_seen_at"),
                            )
                    }
                    return rows
                }
            }
        } catch (e: SQLException) {
            throw translateSql("unknown_label 列表", e)
        }
    }

    /** 批量插入(rows 已带夜与来源信息;批内重复靠唯一约束静默跳过,替换由 deleteBySource 先行保证) */
    fun insertBatch(conn: Connection, rows: List<UnknownLabelDomain>) {
        if (rows.isEmpty()) {
            return
        }
        val sql =
            "INSERT INTO unknown_label (session_id, source_path, kind, signal_index, label, first_seen_at) VALUES (?, ?, ?, ?, ?, ?) " +
                "ON CONFLICT (session_id, source_path, kind, signal_index, label) DO NOTHING"
        try {
            conn.prepareStatement(sql).use { statement ->
                rows.forEach { row ->
                    statement.setLong(1, row.sessionId)
                    statement.setString(2, row.sourcePath)
                    statement.setString(3, row.kind.name)
                    statement.setInt(4, row.signalIndex)
                    statement.setString(5, row.label)
                    statement.setDateTime(6, row.firstSeenAt)
                    statement.addBatch()
                }
                statement.executeBatch()
            }
        } catch (e: SQLException) {
            throw translateSql("unknown_label 批量写入", e)
        }
    }
}
