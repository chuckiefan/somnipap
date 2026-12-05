package com.chuckiefan.somnipap.store.biz.mapper

import com.chuckiefan.somnipap.store.biz.domain.DeviceDomain
import com.chuckiefan.somnipap.store.biz.getDateTime
import com.chuckiefan.somnipap.store.biz.getDateTimeOrNull
import com.chuckiefan.somnipap.store.biz.getStringOrNull
import com.chuckiefan.somnipap.store.biz.setDateTime
import com.chuckiefan.somnipap.store.biz.setDateTimeOrNull
import com.chuckiefan.somnipap.store.biz.setStringOrNull
import com.chuckiefan.somnipap.store.biz.translateSql
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException
import java.time.LocalDateTime

/** device 表访问 */
class DeviceMapper {
    /** 按序列号查找 */
    fun findBySerial(conn: Connection, serial: String): DeviceDomain? =
        one(conn, "SELECT $COLUMNS FROM device WHERE serial = ?") { setString(1, serial) }

    /** 按主键查找 */
    fun findById(conn: Connection, id: Long): DeviceDomain? = one(conn, "SELECT $COLUMNS FROM device WHERE id = ?") { setLong(1, id) }

    /** 最近导入的设备(唯一设备场景;多设备时取最近导入,未导入过的排最后) */
    fun findLatest(conn: Connection): DeviceDomain? {
        val sql = "SELECT $COLUMNS FROM device ORDER BY (last_import_at IS NULL), last_import_at DESC, id LIMIT 1"
        return one(conn, sql) { }
    }

    /** 插入并返回自增 id */
    fun insert(conn: Connection, domain: DeviceDomain): Long {
        val sql = "INSERT INTO device (serial, brand, model, firmware, first_seen_at, last_import_at) VALUES (?, ?, ?, ?, ?, ?)"
        try {
            conn.prepareStatement(sql).use { statement ->
                statement.setString(1, domain.serial)
                statement.setString(2, domain.brand)
                statement.setStringOrNull(3, domain.model)
                statement.setStringOrNull(4, domain.firmware)
                statement.setDateTime(5, domain.firstSeenAt)
                statement.setDateTimeOrNull(6, domain.lastImportAt)
                statement.executeUpdate()
                return GeneratedKeysMapper.longOf(statement, "device")
            }
        } catch (e: SQLException) {
            throw translateSql("device 写入", e)
        }
    }

    /** 更新最近导入时刻 */
    fun updateLastImport(conn: Connection, id: Long, at: LocalDateTime) {
        try {
            conn.prepareStatement("UPDATE device SET last_import_at = ? WHERE id = ?").use { statement ->
                statement.setDateTime(1, at)
                statement.setLong(2, id)
                statement.executeUpdate()
            }
        } catch (e: SQLException) {
            throw translateSql("device 更新", e)
        }
    }

    /* 单行查询的公共路径 */
    private fun one(conn: Connection, sql: String, binder: java.sql.PreparedStatement.() -> Unit): DeviceDomain? = try {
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
        throw translateSql("device 查询", e)
    }

    /* 行映射:列序与 SELECT 清单一一对应 */
    private fun mapRow(rs: ResultSet): DeviceDomain = DeviceDomain(
        id = rs.getLong("id"),
        serial = rs.getString("serial"),
        brand = rs.getString("brand"),
        model = rs.getStringOrNull("model"),
        firmware = rs.getStringOrNull("firmware"),
        firstSeenAt = rs.getDateTime("first_seen_at"),
        lastImportAt = rs.getDateTimeOrNull("last_import_at"),
    )

    private companion object {
        const val COLUMNS = "id, serial, brand, model, firmware, first_seen_at, last_import_at"
    }
}
