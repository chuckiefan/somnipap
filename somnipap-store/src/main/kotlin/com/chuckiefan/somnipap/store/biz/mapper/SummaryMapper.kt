package com.chuckiefan.somnipap.store.biz.mapper

import com.chuckiefan.somnipap.store.biz.domain.SummaryDomain
import com.chuckiefan.somnipap.store.biz.getDoubleOrNull
import com.chuckiefan.somnipap.store.biz.getStringOrNull
import com.chuckiefan.somnipap.store.biz.setDoubleOrNull
import com.chuckiefan.somnipap.store.biz.setStringOrNull
import com.chuckiefan.somnipap.store.biz.translateSql
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException

/** session_summary 表访问 */
class SummaryMapper {
    /** 按夜查找 */
    fun findBySession(conn: Connection, sessionId: Long): SummaryDomain? {
        val sql = "SELECT $COLUMNS FROM session_summary WHERE session_id = ?"
        try {
            conn.prepareStatement(sql).use { statement ->
                statement.setLong(1, sessionId)
                statement.executeQuery().use { rs ->
                    if (!rs.next()) {
                        return null
                    }
                    return mapRow(rs)
                }
            }
        } catch (e: SQLException) {
            throw translateSql("session_summary 查询", e)
        }
    }

    /* 行映射:12 项指标 + raw_json */
    private fun mapRow(rs: ResultSet): SummaryDomain = SummaryDomain(
        sessionId = rs.getLong("session_id"),
        ahi = rs.getDoubleOrNull("ahi"),
        ai = rs.getDoubleOrNull("ai"),
        hi = rs.getDoubleOrNull("hi"),
        leakMedian = rs.getDoubleOrNull("leak_median"),
        leak95p = rs.getDoubleOrNull("leak_95p"),
        leakMax = rs.getDoubleOrNull("leak_max"),
        pressureMedian = rs.getDoubleOrNull("pressure_median"),
        pressure95p = rs.getDoubleOrNull("pressure_95p"),
        pressureMax = rs.getDoubleOrNull("pressure_max"),
        tidalVolumeMedian = rs.getDoubleOrNull("tidal_volume_median"),
        minuteVentilationMedian = rs.getDoubleOrNull("minute_vent_median"),
        maskOnMinutes = rs.getDoubleOrNull("mask_on_min"),
        rawJson = rs.getStringOrNull("raw_json"),
    )

    /** 整行替换:先删后插,调用方持有事务 */
    fun replace(conn: Connection, domain: SummaryDomain) {
        delete(conn, domain.sessionId)
        insert(conn, domain)
    }

    /* 删除该夜汇总行 */
    private fun delete(conn: Connection, sessionId: Long) {
        try {
            conn.prepareStatement("DELETE FROM session_summary WHERE session_id = ?").use { statement ->
                statement.setLong(1, sessionId)
                statement.executeUpdate()
            }
        } catch (e: SQLException) {
            throw translateSql("session_summary 删除", e)
        }
    }

    /* 插入汇总行(12 项指标 + raw_json,卡上缺失的统计记 NULL) */
    private fun insert(conn: Connection, domain: SummaryDomain) {
        val sql =
            "INSERT INTO session_summary (session_id, ahi, ai, hi, leak_median, leak_95p, leak_max, pressure_median, " +
                "pressure_95p, pressure_max, tidal_volume_median, minute_vent_median, mask_on_min, raw_json) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
        try {
            conn.prepareStatement(sql).use { statement ->
                bindMetrics(statement, domain)
                statement.setLong(1, domain.sessionId)
                statement.setString(14, domain.rawJson)
                statement.executeUpdate()
            }
        } catch (e: SQLException) {
            throw translateSql("session_summary 写入", e)
        }
    }

    /* 指标列绑定:ahi 起 12 列 */
    private fun bindMetrics(statement: PreparedStatement, domain: SummaryDomain) {
        statement.setDoubleOrNull(2, domain.ahi)
        statement.setDoubleOrNull(3, domain.ai)
        statement.setDoubleOrNull(4, domain.hi)
        statement.setDoubleOrNull(5, domain.leakMedian)
        statement.setDoubleOrNull(6, domain.leak95p)
        statement.setDoubleOrNull(7, domain.leakMax)
        statement.setDoubleOrNull(8, domain.pressureMedian)
        statement.setDoubleOrNull(9, domain.pressure95p)
        statement.setDoubleOrNull(10, domain.pressureMax)
        statement.setDoubleOrNull(11, domain.tidalVolumeMedian)
        statement.setDoubleOrNull(12, domain.minuteVentilationMedian)
        statement.setDoubleOrNull(13, domain.maskOnMinutes)
    }

    private companion object {
        const val COLUMNS =
            "session_id, ahi, ai, hi, leak_median, leak_95p, leak_max, pressure_median, " +
                "pressure_95p, pressure_max, tidal_volume_median, minute_vent_median, mask_on_min, raw_json"
    }
}
