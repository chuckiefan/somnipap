package com.chuckiefan.somnipap.store.biz.mapper

import com.chuckiefan.somnipap.store.biz.domain.SettingDomain
import com.chuckiefan.somnipap.store.biz.getDoubleOrNull
import com.chuckiefan.somnipap.store.biz.getIntOrNull
import com.chuckiefan.somnipap.store.biz.getStringOrNull
import com.chuckiefan.somnipap.store.biz.setDoubleOrNull
import com.chuckiefan.somnipap.store.biz.setIntOrNull
import com.chuckiefan.somnipap.store.biz.setStringOrNull
import com.chuckiefan.somnipap.store.biz.translateSql
import java.sql.Connection
import java.sql.SQLException

/** therapy_setting 表访问 */
class SettingMapper {
    /** 按夜查找 */
    fun findBySession(conn: Connection, sessionId: Long): SettingDomain? {
        val sql =
            "SELECT session_id, mode, min_pressure, max_pressure, epr_type, epr_level, raw_json " +
                "FROM therapy_setting WHERE session_id = ?"
        try {
            conn.prepareStatement(sql).use { statement ->
                statement.setLong(1, sessionId)
                statement.executeQuery().use { rs ->
                    if (!rs.next()) {
                        return null
                    }
                    return SettingDomain(
                        sessionId = rs.getLong("session_id"),
                        mode = rs.getStringOrNull("mode"),
                        minPressure = rs.getDoubleOrNull("min_pressure"),
                        maxPressure = rs.getDoubleOrNull("max_pressure"),
                        eprType = rs.getStringOrNull("epr_type"),
                        eprLevel = rs.getIntOrNull("epr_level"),
                        rawJson = rs.getStringOrNull("raw_json"),
                    )
                }
            }
        } catch (e: SQLException) {
            throw translateSql("therapy_setting 查询", e)
        }
    }

    /** 整行替换:先删后插,调用方持有事务;该夜无设置数据时不调用 */
    fun replace(conn: Connection, domain: SettingDomain) {
        try {
            conn.prepareStatement("DELETE FROM therapy_setting WHERE session_id = ?").use { statement ->
                statement.setLong(1, domain.sessionId)
                statement.executeUpdate()
            }
            val sql =
                "INSERT INTO therapy_setting (session_id, mode, min_pressure, max_pressure, epr_type, epr_level, raw_json) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?)"
            conn.prepareStatement(sql).use { statement ->
                statement.setLong(1, domain.sessionId)
                statement.setStringOrNull(2, domain.mode)
                statement.setDoubleOrNull(3, domain.minPressure)
                statement.setDoubleOrNull(4, domain.maxPressure)
                statement.setStringOrNull(5, domain.eprType)
                statement.setIntOrNull(6, domain.eprLevel)
                statement.setStringOrNull(7, domain.rawJson)
                statement.executeUpdate()
            }
        } catch (e: SQLException) {
            throw translateSql("therapy_setting 写入", e)
        }
    }
}
