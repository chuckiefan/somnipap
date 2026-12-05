package com.chuckiefan.somnipap.store.biz.mapper

import com.chuckiefan.somnipap.store.biz.bo.SessionStatsBo
import com.chuckiefan.somnipap.store.biz.domain.SessionDomain
import com.chuckiefan.somnipap.store.biz.getDateTime
import com.chuckiefan.somnipap.store.biz.getDateTimeOrNull
import com.chuckiefan.somnipap.store.biz.getDoubleOrNull
import com.chuckiefan.somnipap.store.biz.param.SessionCoreParam
import com.chuckiefan.somnipap.store.biz.param.SessionRangeParam
import com.chuckiefan.somnipap.store.biz.setDateTimeOrNull
import com.chuckiefan.somnipap.store.biz.setDoubleOrNull
import com.chuckiefan.somnipap.store.biz.setStringOrNull
import com.chuckiefan.somnipap.store.biz.translateSql
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import java.time.LocalDate

/** session 表访问 */
class SessionMapper {
    /** 按主键查找 */
    fun findById(conn: Connection, id: Long): SessionDomain? = one(conn, "SELECT $COLUMNS FROM session WHERE id = ?") { setLong(1, id) }

    /** 按设备与治疗日查找 */
    fun findByDate(conn: Connection, deviceId: Long, sessionDate: LocalDate): SessionDomain? =
        one(conn, "SELECT $COLUMNS FROM session WHERE device_id = ? AND session_date = ?") {
            setLong(1, deviceId)
            setString(2, sessionDate.toString())
        }

    /** 最新治疗夜(日期最大;无夜时返回 null) */
    fun findLatest(conn: Connection, deviceId: Long): SessionDomain? = one(
        conn,
        "SELECT $COLUMNS FROM session WHERE device_id = ? ORDER BY session_date DESC LIMIT 1",
        deviceId,
    )

    /** 单行查询 */
    private fun one(conn: Connection, sql: String, deviceId: Long): SessionDomain? = try {
        conn.prepareStatement(sql).use { statement ->
            statement.setLong(1, deviceId)
            statement.executeQuery().use { rs ->
                if (rs.next()) {
                    mapRow(rs)
                } else {
                    null
                }
            }
        }
    } catch (e: SQLException) {
        throw translateSql("session 最新夜查询", e)
    }

    /** 范围查询夜列表(limit 截断):默认日期升序;newestFirst 时取最近的夜,按日期降序返回 */
    fun listByRange(conn: Connection, param: SessionRangeParam): List<SessionDomain> {
        val filter = rangeFilter(param)
        val order = if (param.newestFirst) "DESC" else "ASC"
        val sql = "SELECT $COLUMNS FROM session WHERE ${filter.clauses.joinToString(" AND ")} ORDER BY session_date $order LIMIT ?"
        try {
            conn.prepareStatement(sql).use { statement ->
                filter.arguments.forEachIndexed { index, argument -> statement.setString(index + 1, argument) }
                statement.setInt(filter.arguments.size + 1, param.limit)
                statement.executeQuery().use { rs ->
                    val rows = ArrayList<SessionDomain>()
                    while (rs.next()) {
                        rows += mapRow(rs)
                    }
                    return rows
                }
            }
        } catch (e: SQLException) {
            throw translateSql("session 范围查询", e)
        }
    }

    /* 范围过滤条件(device 匹配恒在,日期端可选) */
    private fun rangeFilter(param: SessionRangeParam): RangeFilter {
        val clauses = ArrayList<String>()
        val arguments = ArrayList<String>()
        clauses += "device_id = ?"
        arguments += param.deviceId.toString()
        if (param.from != null) {
            clauses += "session_date >= ?"
            arguments += param.from.toString()
        }
        if (param.to != null) {
            clauses += "session_date <= ?"
            arguments += param.to.toString()
        }
        return RangeFilter(clauses, arguments)
    }

    /* 过滤条件的 SQL 片段与实参 */
    private data class RangeFilter(val clauses: List<String>, val arguments: List<String>)

    /** 设备概况聚合:夜数与首末日期 */
    fun stats(conn: Connection, deviceId: Long): SessionStatsBo {
        val sql = "SELECT COUNT(*), MIN(session_date), MAX(session_date) FROM session WHERE device_id = ?"
        try {
            conn.prepareStatement(sql).use { statement ->
                statement.setLong(1, deviceId)
                statement.executeQuery().use { rs ->
                    rs.next()
                    val count = rs.getLong(1)
                    val first = rs.getString(2)?.let { LocalDate.parse(it) }
                    val last = rs.getString(3)?.let { LocalDate.parse(it) }
                    return SessionStatsBo(count, first, last)
                }
            }
        } catch (e: SQLException) {
            throw translateSql("session 统计", e)
        }
    }

    /** 插入并返回自增 id */
    fun insert(conn: Connection, domain: SessionDomain): Long {
        val sql =
            "INSERT INTO session (device_id, session_date, start_at, end_at, duration_min, utc_offset, source_hash, imported_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
        try {
            conn.prepareStatement(sql).use { statement ->
                statement.setLong(1, domain.deviceId)
                statement.setString(2, domain.sessionDate.toString())
                bindCore(statement, 3, coreOf(domain))
                statement.executeUpdate()
                return GeneratedKeysMapper.longOf(statement, "session")
            }
        } catch (e: SQLException) {
            throw translateSql("session 写入", e)
        }
    }

    /** 更新核心列(按主键) */
    fun updateCore(conn: Connection, id: Long, param: SessionCoreParam) {
        val sql =
            "UPDATE session SET start_at = ?, end_at = ?, duration_min = ?, utc_offset = ?, source_hash = ?, imported_at = ? WHERE id = ?"
        try {
            conn.prepareStatement(sql).use { statement ->
                bindCore(statement, 1, param)
                statement.setLong(7, id)
                statement.executeUpdate()
            }
        } catch (e: SQLException) {
            throw translateSql("session 更新", e)
        }
    }

    /* 核心列绑定:start_at 起 6 列,载荷复用 SessionCoreParam */
    private fun bindCore(statement: PreparedStatement, offset: Int, param: SessionCoreParam) {
        statement.setDateTimeOrNull(offset, param.startAt)
        statement.setDateTimeOrNull(offset + 1, param.endAt)
        statement.setDoubleOrNull(offset + 2, param.durationMinutes)
        statement.setStringOrNull(offset + 3, param.utcOffset)
        statement.setString(offset + 4, param.sourceHash)
        statement.setString(offset + 5, param.importedAt.toString())
    }

    /* 领域行转核心列载荷(data 类构造器不占形参名额) */
    private fun coreOf(domain: SessionDomain): SessionCoreParam = SessionCoreParam(
        deviceId = domain.deviceId,
        sessionDate = domain.sessionDate,
        startAt = domain.startAt,
        endAt = domain.endAt,
        durationMinutes = domain.durationMinutes,
        utcOffset = domain.utcOffset,
        sourceHash = domain.sourceHash,
        importedAt = domain.importedAt,
    )

    /* 单行查询的公共路径 */
    private fun one(conn: Connection, sql: String, binder: PreparedStatement.() -> Unit): SessionDomain? = try {
        conn.prepareStatement(sql).use { statement ->
            statement.binder()
            statement.executeQuery().use { rs ->
                if (!rs.next()) {
                    null
                } else {
                    mapRow(rs)
                }
            }
        }
    } catch (e: SQLException) {
        throw translateSql("session 查询", e)
    }

    private fun mapRow(rs: ResultSet): SessionDomain = SessionDomain(
        id = rs.getLong("id"),
        deviceId = rs.getLong("device_id"),
        sessionDate = LocalDate.parse(rs.getString("session_date")),
        startAt = rs.getDateTimeOrNull("start_at"),
        endAt = rs.getDateTimeOrNull("end_at"),
        durationMinutes = rs.getDoubleOrNull("duration_min"),
        utcOffset = rs.getString("utc_offset"),
        sourceHash = rs.getString("source_hash"),
        importedAt = rs.getDateTime("imported_at"),
    )

    private companion object {
        const val COLUMNS = "id, device_id, session_date, start_at, end_at, duration_min, utc_offset, source_hash, imported_at"
    }
}
