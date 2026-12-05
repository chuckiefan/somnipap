package com.chuckiefan.somnipap.store.biz.service

import com.chuckiefan.somnipap.store.biz.domain.SourceFileDomain
import com.chuckiefan.somnipap.store.biz.mapper.SourceFileMapper
import java.sql.Connection

/** source_file 表服务:单表读写,只被 action 调用 */
class SourceFileService {
    private val mapper = SourceFileMapper()

    /** 按设备与相对路径取 */
    fun findByPath(conn: Connection, deviceId: Long, relativePath: String): SourceFileDomain? =
        mapper.findByPath(conn, deviceId, relativePath)

    /** 按夜统计登记文件数 */
    fun countBySession(conn: Connection, sessionId: Long): Long = mapper.countBySession(conn, sessionId)

    /** 按夜取全部文件 */
    fun findBySession(conn: Connection, sessionId: Long): List<SourceFileDomain> = mapper.findBySession(conn, sessionId)

    /** 插入新登记行 */
    fun insert(conn: Connection, domain: SourceFileDomain): Long = mapper.insert(conn, domain)

    /** 更新登记行(内容哈希变化) */
    fun update(conn: Connection, domain: SourceFileDomain) {
        mapper.update(conn, domain)
    }
}
