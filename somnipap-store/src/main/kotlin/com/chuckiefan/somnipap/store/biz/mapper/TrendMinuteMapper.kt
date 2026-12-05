package com.chuckiefan.somnipap.store.biz.mapper

import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.store.biz.bo.MinuteAggregateBo
import com.chuckiefan.somnipap.store.biz.domain.TrendMinuteDomain
import com.chuckiefan.somnipap.store.biz.domain.TrendTripletDomain
import com.chuckiefan.somnipap.store.biz.getDoubleOrNull
import com.chuckiefan.somnipap.store.biz.label.TrendColumnCatalog
import com.chuckiefan.somnipap.store.biz.param.MinuteRangeParam
import com.chuckiefan.somnipap.store.biz.setDoubleOrNull
import com.chuckiefan.somnipap.store.biz.translateSql
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException

/** trend_minute 表访问(分钟预聚合查询服务层) */
class TrendMinuteMapper {
    /** 按夜替换全部分钟行(分钟表是导入时重建的服务层) */
    fun replaceSession(conn: Connection, sessionId: Long, rows: List<TrendMinuteDomain>) {
        try {
            conn.prepareStatement("DELETE FROM trend_minute WHERE session_id = ?").use { statement ->
                statement.setLong(1, sessionId)
                statement.executeUpdate()
            }
            insertBatch(conn, rows)
        } catch (e: SQLException) {
            throw translateSql("trend_minute 替换", e)
        }
    }

    /** 范围读取分钟行(分钟序号闭区间) */
    fun listByRange(conn: Connection, param: MinuteRangeParam): List<MinuteAggregateBo> {
        val sql = "SELECT $COLUMNS FROM trend_minute WHERE session_id = ? AND minute BETWEEN ? AND ? ORDER BY minute"
        try {
            conn.prepareStatement(sql).use { statement ->
                statement.setLong(1, param.sessionId)
                statement.setLong(2, param.fromMinute)
                statement.setLong(3, param.toMinute)
                statement.executeQuery().use { rs ->
                    val rows = ArrayList<MinuteAggregateBo>()
                    while (rs.next()) {
                        rows += MinuteAggregateBo(rs.getLong("minute"), readTriplets(rs))
                    }
                    return rows
                }
            }
        } catch (e: SQLException) {
            throw translateSql("trend_minute 范围查询", e)
        }
    }

    /* 分钟行批量写入 */
    private fun insertBatch(conn: Connection, rows: List<TrendMinuteDomain>) {
        if (rows.isEmpty()) {
            return
        }
        val columns =
            TrendColumnCatalog.minutePrefixes.values
                .flatMap { prefix -> listOf("${prefix}_min", "${prefix}_mean", "${prefix}_max") }
        val sql =
            "INSERT INTO trend_minute (session_id, minute, ${columns.joinToString(",")}) " +
                "VALUES (?, ?, ${columns.joinToString(",") { "?" }})"
        try {
            conn.prepareStatement(sql).use { statement ->
                rows.forEach { row ->
                    statement.setLong(1, row.sessionId)
                    statement.setLong(2, row.minute)
                    bindTriplets(statement, row)
                    statement.addBatch()
                }
                statement.executeBatch()
            }
        } catch (e: SQLException) {
            throw translateSql("trend_minute 批量写入", e)
        }
    }

    /* 三元组绑定:按分钟前缀目录的固定顺序 */
    private fun bindTriplets(statement: PreparedStatement, row: TrendMinuteDomain) {
        TrendColumnCatalog.minutePrefixes.keys.forEachIndexed { index, channel ->
            val triplet = tripletOf(row, channel)
            val base = 3 + index * 3
            statement.setDoubleOrNull(base, triplet?.min)
            statement.setDoubleOrNull(base + 1, triplet?.mean)
            statement.setDoubleOrNull(base + 2, triplet?.max)
        }
    }

    /* 分钟行的通道读取器(映射表,避免超复杂分支) */
    private val tripletReaders: Map<TrendChannel, (TrendMinuteDomain) -> TrendTripletDomain?> =
        mapOf(
            TrendChannel.LEAK to { it.leak },
            TrendChannel.TIDAL_VOLUME to { it.tidalVolume },
            TrendChannel.MINUTE_VENTILATION to { it.minuteVentilation },
            TrendChannel.RESPIRATORY_RATE to { it.respiratoryRate },
            TrendChannel.IPAP to { it.ipap },
            TrendChannel.EPAP to { it.epap },
            TrendChannel.THERAPY_PRESSURE to { it.therapyPressure },
            TrendChannel.SNORE_INDEX to { it.snoreIndex },
            TrendChannel.FLOW_LIMITATION to { it.flowLimitation },
            TrendChannel.MASK_PRESSURE to { it.maskPressure },
        )

    /* 通道在分钟行里的三元组 */
    private fun tripletOf(row: TrendMinuteDomain, channel: TrendChannel): TrendTripletDomain? = tripletReaders[channel]?.invoke(row)

    /* 按目录顺序读出三元组 */
    private fun readTriplets(rs: ResultSet): Map<TrendChannel, TrendTripletDomain> {
        val triplets = LinkedHashMap<TrendChannel, TrendTripletDomain>()
        TrendColumnCatalog.minutePrefixes.forEach { (channel, prefix) ->
            val triplet = readTriplet(rs, prefix)
            if (triplet != null) {
                triplets[channel] = triplet
            }
        }
        return triplets
    }

    /* 单通道三元组读取;三个列全空时视为无数据 */
    private fun readTriplet(rs: ResultSet, prefix: String): TrendTripletDomain? {
        val min = rs.getDoubleOrNull("${prefix}_min")
        val mean = rs.getDoubleOrNull("${prefix}_mean")
        val max = rs.getDoubleOrNull("${prefix}_max")
        if (min == null && mean == null && max == null) {
            return null
        }
        return TrendTripletDomain(min, mean, max)
    }

    private companion object {
        val COLUMNS: String =
            (
                listOf("minute") +
                    TrendColumnCatalog.minutePrefixes.values
                        .flatMap { prefix -> listOf("${prefix}_min", "${prefix}_mean", "${prefix}_max") }
                )
                .joinToString(", ")
    }
}
