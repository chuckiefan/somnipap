package com.chuckiefan.somnipap.store.biz.mapper

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.store.biz.domain.EventDomain
import com.chuckiefan.somnipap.store.biz.getDoubleOrNull
import com.chuckiefan.somnipap.store.biz.getStringOrNull
import com.chuckiefan.somnipap.store.biz.param.EventBatchParam
import com.chuckiefan.somnipap.store.biz.param.EventListParam
import com.chuckiefan.somnipap.store.biz.param.OffsetShiftParam
import com.chuckiefan.somnipap.store.biz.setDoubleOrNull
import com.chuckiefan.somnipap.store.biz.setStringOrNull
import com.chuckiefan.somnipap.store.biz.shiftOffsets
import com.chuckiefan.somnipap.store.biz.translateSql
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException

/** respiratory_event 表访问 */
class EventMapper {
    /** 按来源文件删除(单文件数据替换) */
    fun deleteByFile(conn: Connection, fileId: Long) {
        try {
            conn.prepareStatement("DELETE FROM respiratory_event WHERE file_id = ?").use { statement ->
                statement.setLong(1, fileId)
                statement.executeUpdate()
            }
        } catch (e: SQLException) {
            throw translateSql("respiratory_event 按文件删除", e)
        }
    }

    /** 整夜平移偏移(夜起点前移时对齐留存行) */
    fun shiftOffsets(conn: Connection, shift: OffsetShiftParam) = conn.shiftOffsets("respiratory_event", shift)

    /** 按夜列出事件(类型过滤可省,偏移升序,SQL 端 LIMIT/OFFSET 截断) */
    fun listBySession(conn: Connection, param: EventListParam): List<EventDomain> = try {
        conn.prepareStatement(selectSql(param.type)).use { statement ->
            bindFilter(statement, param)
            statement.executeQuery().use { rs ->
                val rows = ArrayList<EventDomain>()
                while (rs.next()) {
                    rows += mapRow(rs)
                }
                return rows
            }
        }
    } catch (e: SQLException) {
        throw translateSql("respiratory_event 按夜查询", e)
    }

    /* 列表语句:类型过滤可省 */
    private fun selectSql(type: RespiratoryEventType?): String = if (type == null) {
        "SELECT $COLUMNS FROM respiratory_event WHERE session_id = ? ORDER BY offset_s LIMIT ? OFFSET ?"
    } else {
        "SELECT $COLUMNS FROM respiratory_event WHERE session_id = ? AND type = ? ORDER BY offset_s LIMIT ? OFFSET ?"
    }

    /* 参数绑定:夜主键、可选类型、条数与偏移 */
    private fun bindFilter(statement: PreparedStatement, param: EventListParam) {
        statement.setLong(1, param.sessionId)
        if (param.type != null) {
            statement.setString(2, param.type.name)
            statement.setInt(3, param.limit)
            statement.setInt(4, param.offset)
        } else {
            statement.setInt(2, param.limit)
            statement.setInt(3, param.offset)
        }
    }

    /** 按夜统计事件总数(类型过滤可省) */
    fun countBySession(conn: Connection, sessionId: Long, type: RespiratoryEventType?): Long {
        val sql =
            if (type == null) {
                "SELECT COUNT(*) FROM respiratory_event WHERE session_id = ?"
            } else {
                "SELECT COUNT(*) FROM respiratory_event WHERE session_id = ? AND type = ?"
            }
        try {
            conn.prepareStatement(sql).use { statement ->
                statement.setLong(1, sessionId)
                if (type != null) {
                    statement.setString(2, type.name)
                }
                statement.executeQuery().use { rs ->
                    rs.next()
                    return rs.getLong(1)
                }
            }
        } catch (e: SQLException) {
            throw translateSql("respiratory_event 计数", e)
        }
    }

    /** 批量写入单文件的事件行 */
    fun insertBatch(conn: Connection, param: EventBatchParam) {
        if (param.rows.isEmpty()) {
            return
        }
        val sql = "INSERT INTO respiratory_event (session_id, file_id, offset_s, duration_s, type, raw_json) VALUES (?, ?, ?, ?, ?, ?)"
        try {
            conn.prepareStatement(sql).use { statement ->
                param.rows.forEach { row ->
                    statement.setLong(1, param.sessionId)
                    statement.setLong(2, param.fileId)
                    statement.setLong(3, row.offsetSeconds)
                    statement.setDoubleOrNull(4, row.durationSeconds)
                    statement.setString(5, row.type.name)
                    statement.setStringOrNull(6, row.rawJson)
                    statement.addBatch()
                }
                statement.executeBatch()
            }
        } catch (e: SQLException) {
            throw translateSql("respiratory_event 批量写入", e)
        }
    }

    private fun mapRow(rs: ResultSet): EventDomain = EventDomain(
        sessionId = rs.getLong("session_id"),
        fileId = rs.getLong("file_id"),
        offsetSeconds = rs.getLong("offset_s"),
        durationSeconds = rs.getDoubleOrNull("duration_s"),
        type = RespiratoryEventType.valueOf(rs.getString("type")),
        rawJson = rs.getStringOrNull("raw_json"),
    )

    private companion object {
        const val COLUMNS = "session_id, file_id, offset_s, duration_s, type, raw_json"
    }
}
