package com.chuckiefan.somnipap.store.biz.mapper

import com.chuckiefan.somnipap.store.biz.domain.TrendSampleDomain
import com.chuckiefan.somnipap.store.biz.getDoubleOrNull
import com.chuckiefan.somnipap.store.biz.param.OffsetShiftParam
import com.chuckiefan.somnipap.store.biz.setDoubleOrNull
import com.chuckiefan.somnipap.store.biz.shiftOffsets
import com.chuckiefan.somnipap.store.biz.translateSql
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException

/** trend_sample 表访问(2 秒趋势入库真相) */
class TrendSampleMapper {
    /** 按来源文件删除(单文件数据替换) */
    fun deleteByFile(conn: Connection, fileId: Long) {
        try {
            conn.prepareStatement("DELETE FROM trend_sample WHERE file_id = ?").use { statement ->
                statement.setLong(1, fileId)
                statement.executeUpdate()
            }
        } catch (e: SQLException) {
            throw translateSql("trend_sample 按文件删除", e)
        }
    }

    /** 整夜平移偏移(夜起点前移时对齐留存行) */
    fun shiftOffsets(conn: Connection, shift: OffsetShiftParam) = conn.shiftOffsets("trend_sample", shift)

    /** 按夜全量读取(分钟预聚合重建) */
    fun findBySession(conn: Connection, sessionId: Long): List<TrendSampleDomain> {
        val sql = "SELECT $COLUMNS FROM trend_sample WHERE session_id = ? ORDER BY offset_s"
        try {
            conn.prepareStatement(sql).use { statement ->
                statement.setLong(1, sessionId)
                statement.executeQuery().use { rs ->
                    val rows = ArrayList<TrendSampleDomain>()
                    while (rs.next()) {
                        rows += mapRow(rs)
                    }
                    return rows
                }
            }
        } catch (e: SQLException) {
            throw translateSql("trend_sample 按夜查询", e)
        }
    }

    /** 按夜统计样本行数(导入报告使用) */
    fun countBySession(conn: Connection, sessionId: Long): Long {
        try {
            conn.prepareStatement("SELECT COUNT(*) FROM trend_sample WHERE session_id = ?").use { statement ->
                statement.setLong(1, sessionId)
                statement.executeQuery().use { rs ->
                    rs.next()
                    return rs.getLong(1)
                }
            }
        } catch (e: SQLException) {
            throw translateSql("trend_sample 计数", e)
        }
    }

    /** 批量插入单文件的样本行(rows 已带来源文件) */
    fun insertBatch(conn: Connection, sessionId: Long, rows: List<TrendSampleDomain>) {
        if (rows.isEmpty()) {
            return
        }
        val sql =
            "INSERT INTO trend_sample (session_id, file_id, offset_s, leak_l_min, tidal_ml, minute_vent_l, resp_rate, ipap_cmh2o, " +
                "epap_cmh2o, pressure_cmh2o, snore_index, flow_limit_pct, mask_pressure_cmh2o) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
        try {
            conn.prepareStatement(sql).use { statement ->
                rows.forEach { row -> bindRow(statement, sessionId, row) }
                statement.executeBatch()
            }
        } catch (e: SQLException) {
            throw translateSql("trend_sample 批量写入", e)
        }
    }

    /* 行绑定 */
    private fun bindRow(statement: PreparedStatement, sessionId: Long, row: TrendSampleDomain) {
        statement.setLong(1, sessionId)
        statement.setLong(2, row.fileId)
        statement.setLong(3, row.offsetSeconds)
        statement.setDoubleOrNull(4, row.leak)
        statement.setDoubleOrNull(5, row.tidalVolume)
        statement.setDoubleOrNull(6, row.minuteVentilation)
        statement.setDoubleOrNull(7, row.respiratoryRate)
        statement.setDoubleOrNull(8, row.ipap)
        statement.setDoubleOrNull(9, row.epap)
        statement.setDoubleOrNull(10, row.therapyPressure)
        statement.setDoubleOrNull(11, row.snoreIndex)
        statement.setDoubleOrNull(12, row.flowLimitation)
        statement.setDoubleOrNull(13, row.maskPressure)
        statement.addBatch()
    }

    private fun mapRow(rs: ResultSet): TrendSampleDomain = TrendSampleDomain(
        fileId = rs.getLong("file_id"),
        offsetSeconds = rs.getLong("offset_s"),
        leak = rs.getDoubleOrNull("leak_l_min"),
        tidalVolume = rs.getDoubleOrNull("tidal_ml"),
        minuteVentilation = rs.getDoubleOrNull("minute_vent_l"),
        respiratoryRate = rs.getDoubleOrNull("resp_rate"),
        ipap = rs.getDoubleOrNull("ipap_cmh2o"),
        epap = rs.getDoubleOrNull("epap_cmh2o"),
        therapyPressure = rs.getDoubleOrNull("pressure_cmh2o"),
        snoreIndex = rs.getDoubleOrNull("snore_index"),
        flowLimitation = rs.getDoubleOrNull("flow_limit_pct"),
        maskPressure = rs.getDoubleOrNull("mask_pressure_cmh2o"),
    )

    private companion object {
        const val COLUMNS =
            "file_id, offset_s, leak_l_min, tidal_ml, minute_vent_l, resp_rate, ipap_cmh2o, " +
                "epap_cmh2o, pressure_cmh2o, snore_index, flow_limit_pct, mask_pressure_cmh2o"
    }
}
