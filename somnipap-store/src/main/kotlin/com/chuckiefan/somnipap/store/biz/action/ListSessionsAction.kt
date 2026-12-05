package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.query.SessionListItem
import com.chuckiefan.somnipap.store.biz.factory.DomainFactory
import com.chuckiefan.somnipap.store.biz.param.SessionRangeParam
import com.chuckiefan.somnipap.store.biz.service.SessionService
import com.chuckiefan.somnipap.store.biz.service.SummaryService
import java.sql.Connection

/** 夜列表查询:夜行与该夜汇总拼装(输出一律按日期升序) */
class ListSessionsAction {
    /** 范围查询夜列表:newestFirst 时 limit 保留最近的夜,输出仍按日期升序 */
    fun list(conn: Connection, param: SessionRangeParam): List<SessionListItem> {
        val sessions = SessionService().listByRange(conn, param)
        val ordered = if (param.newestFirst) sessions.asReversed() else sessions
        val summaries = SummaryService()
        return ordered.map { session ->
            val summary = session.id?.let { summaries.findBySession(conn, it) }
            DomainFactory.sessionListItem(session, summary)
        }
    }
}
