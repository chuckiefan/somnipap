package com.chuckiefan.somnipap.store.biz.service

import com.chuckiefan.somnipap.store.biz.domain.TrendSampleDomain
import com.chuckiefan.somnipap.store.biz.mapper.TrendSampleMapper
import java.sql.Connection

/** trend_sample 表服务:单表读写,只被 action 调用 */
class TrendSampleService {
    private val mapper = TrendSampleMapper()

    /** 按来源文件删除(单文件替换) */
    fun deleteByFile(conn: Connection, fileId: Long) {
        mapper.deleteByFile(conn, fileId)
    }

    /** 按夜全量读取(分钟重建) */
    fun findBySession(conn: Connection, sessionId: Long): List<TrendSampleDomain> = mapper.findBySession(conn, sessionId)

    /** 按夜统计样本行数(导入报告使用) */
    fun countBySession(conn: Connection, sessionId: Long): Long = mapper.countBySession(conn, sessionId)

    /** 批量写入单文件的样本(rows 已带来源文件) */
    fun insertBatch(conn: Connection, sessionId: Long, rows: List<TrendSampleDomain>) {
        mapper.insertBatch(conn, sessionId, rows)
    }
}
