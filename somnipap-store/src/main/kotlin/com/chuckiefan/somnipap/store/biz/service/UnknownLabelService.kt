package com.chuckiefan.somnipap.store.biz.service

import com.chuckiefan.somnipap.store.biz.domain.UnknownLabelDomain
import com.chuckiefan.somnipap.store.biz.mapper.UnknownLabelMapper
import java.sql.Connection

/** unknown_label 表服务:单表读写,只被 action 调用 */
class UnknownLabelService {
    private val mapper = UnknownLabelMapper()

    /** 按来源文件删除(单文件替换) */
    fun deleteBySource(conn: Connection, sessionId: Long, sourcePath: String) {
        mapper.deleteBySource(conn, sessionId, sourcePath)
    }

    /** 按夜统计未识别标签数 */
    fun countBySession(conn: Connection, sessionId: Long): Long = mapper.countBySession(conn, sessionId)

    /** 全表列出(doctor 报告) */
    fun listAll(conn: Connection): List<UnknownLabelDomain> = mapper.listAll(conn)

    /** 批量写入(rows 已带夜与来源信息) */
    fun insertBatch(conn: Connection, rows: List<UnknownLabelDomain>) {
        mapper.insertBatch(conn, rows)
    }
}
