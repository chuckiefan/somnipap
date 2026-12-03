package com.chuckiefan.somnipap.store.biz.mapper

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.store.biz.domain.SourceFileDomain
import com.chuckiefan.somnipap.store.biz.getBooleanByInt
import com.chuckiefan.somnipap.store.biz.getDateTime
import com.chuckiefan.somnipap.store.biz.getDateTimeOrNull
import com.chuckiefan.somnipap.store.biz.getDoubleOrNull
import com.chuckiefan.somnipap.store.biz.getIntOrNull
import com.chuckiefan.somnipap.store.biz.getLongOrNull
import com.chuckiefan.somnipap.store.biz.getStringOrNull
import com.chuckiefan.somnipap.store.biz.setBooleanAsInt
import com.chuckiefan.somnipap.store.biz.setDateTime
import com.chuckiefan.somnipap.store.biz.setDateTimeOrNull
import com.chuckiefan.somnipap.store.biz.setDoubleOrNull
import com.chuckiefan.somnipap.store.biz.setIntOrNull
import com.chuckiefan.somnipap.store.biz.setLongOrNull
import com.chuckiefan.somnipap.store.biz.setStringOrNull
import com.chuckiefan.somnipap.store.biz.translateSql
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException

/** source_file 表访问 */
class SourceFileMapper {
    /** 按设备与相对路径查找 */
    fun findByPath(conn: Connection, deviceId: Long, relativePath: String): SourceFileDomain? {
        val sql = "SELECT $COLUMNS FROM source_file WHERE device_id = ? AND relative_path = ?"
        try {
            conn.prepareStatement(sql).use { statement ->
                statement.setLong(1, deviceId)
                statement.setString(2, relativePath)
                statement.executeQuery().use { rs ->
                    if (!rs.next()) {
                        return null
                    }
                    return mapRow(rs)
                }
            }
        } catch (e: SQLException) {
            throw translateSql("source_file 查询", e)
        }
    }

    /** 按夜统计登记文件数 */
    fun countBySession(conn: Connection, sessionId: Long): Long {
        try {
            conn.prepareStatement("SELECT COUNT(*) FROM source_file WHERE session_id = ?").use { statement ->
                statement.setLong(1, sessionId)
                statement.executeQuery().use { rs ->
                    rs.next()
                    return rs.getLong(1)
                }
            }
        } catch (e: SQLException) {
            throw translateSql("source_file 计数", e)
        }
    }

    /** 按治疗夜查找(全卡级文件的 session_id 为空,不出现在结果中) */
    fun findBySession(conn: Connection, sessionId: Long): List<SourceFileDomain> {
        val sql = "SELECT $COLUMNS FROM source_file WHERE session_id = ? ORDER BY relative_path"
        try {
            conn.prepareStatement(sql).use { statement ->
                statement.setLong(1, sessionId)
                statement.executeQuery().use { rs ->
                    val rows = ArrayList<SourceFileDomain>()
                    while (rs.next()) {
                        rows += mapRow(rs)
                    }
                    return rows
                }
            }
        } catch (e: SQLException) {
            throw translateSql("source_file 按夜查询", e)
        }
    }

    /** 插入并返回自增 id */
    fun insert(conn: Connection, domain: SourceFileDomain): Long {
        val sql =
            "INSERT INTO source_file (device_id, session_id, relative_path, kind, content_hash, started_at, record_count, " +
                "sample_rate_hz, channels, crc_present, archive_path, bytes, imported_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
        try {
            conn.prepareStatement(sql).use { statement ->
                statement.setLong(1, domain.deviceId)
                statement.setLongOrNull(2, domain.sessionId)
                statement.setString(3, domain.relativePath)
                statement.setString(4, domain.kind.name)
                statement.setString(5, domain.contentHash)
                statement.setDateTimeOrNull(6, domain.startedAt)
                statement.setIntOrNull(7, domain.recordCount)
                statement.setDoubleOrNull(8, domain.sampleRateHz)
                statement.setStringOrNull(9, domain.channels)
                statement.setBooleanAsInt(10, domain.crcPresent)
                statement.setString(11, domain.archivePath)
                statement.setLong(12, domain.bytes)
                statement.setDateTime(13, domain.importedAt)
                statement.executeUpdate()
                return GeneratedKeysMapper.longOf(statement, "source_file")
            }
        } catch (e: SQLException) {
            throw translateSql("source_file 写入", e)
        }
    }

    /** 按主键更新(内容哈希变化重新登记,或归属夜变化时搬移;归属夜一并更新) */
    fun update(conn: Connection, domain: SourceFileDomain) {
        val sql =
            "UPDATE source_file SET session_id = ?, content_hash = ?, started_at = ?, record_count = ?, sample_rate_hz = ?, " +
                "channels = ?, crc_present = ?, archive_path = ?, bytes = ?, imported_at = ? WHERE id = ?"
        try {
            conn.prepareStatement(sql).use { statement ->
                statement.setLongOrNull(1, domain.sessionId)
                statement.setString(2, domain.contentHash)
                statement.setDateTimeOrNull(3, domain.startedAt)
                statement.setIntOrNull(4, domain.recordCount)
                statement.setDoubleOrNull(5, domain.sampleRateHz)
                statement.setStringOrNull(6, domain.channels)
                statement.setBooleanAsInt(7, domain.crcPresent)
                statement.setString(8, domain.archivePath)
                statement.setLong(9, domain.bytes)
                statement.setDateTime(10, domain.importedAt)
                statement.setLong(11, requireNotNull(domain.id) { "update 需要非空 id" })
                statement.executeUpdate()
            }
        } catch (e: SQLException) {
            throw translateSql("source_file 更新", e)
        }
    }

    private fun mapRow(rs: ResultSet): SourceFileDomain = SourceFileDomain(
        id = rs.getLong("id"),
        deviceId = rs.getLong("device_id"),
        sessionId = rs.getLongOrNull("session_id"),
        relativePath = rs.getString("relative_path"),
        kind = FileKind.valueOf(rs.getString("kind")),
        contentHash = rs.getString("content_hash"),
        startedAt = rs.getDateTimeOrNull("started_at"),
        recordCount = rs.getIntOrNull("record_count"),
        sampleRateHz = rs.getDoubleOrNull("sample_rate_hz"),
        channels = rs.getStringOrNull("channels"),
        crcPresent = rs.getBooleanByInt("crc_present"),
        archivePath = rs.getString("archive_path"),
        bytes = rs.getLong("bytes"),
        importedAt = rs.getDateTime("imported_at"),
    )

    private companion object {
        const val COLUMNS =
            "id, device_id, session_id, relative_path, kind, content_hash, started_at, record_count, " +
                "sample_rate_hz, channels, crc_present, archive_path, bytes, imported_at"
    }
}
