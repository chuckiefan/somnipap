package com.chuckiefan.somnipap.store.biz.service

import com.chuckiefan.somnipap.store.biz.domain.SummaryDomain
import com.chuckiefan.somnipap.store.biz.mapper.SummaryMapper
import java.sql.Connection

/** session_summary 表服务:单表读写,只被 action 调用 */
class SummaryService {
    private val mapper = SummaryMapper()

    /** 按夜取汇总 */
    fun findBySession(conn: Connection, sessionId: Long): SummaryDomain? = mapper.findBySession(conn, sessionId)

    /** 整行替换 */
    fun replace(conn: Connection, domain: SummaryDomain) {
        mapper.replace(conn, domain)
    }
}
