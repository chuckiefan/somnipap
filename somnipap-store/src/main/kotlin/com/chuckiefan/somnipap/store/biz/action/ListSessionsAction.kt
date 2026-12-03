package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.query.SessionListItem
import com.chuckiefan.somnipap.store.biz.factory.DomainFactory
import com.chuckiefan.somnipap.store.biz.param.SessionRangeParam
import com.chuckiefan.somnipap.store.biz.service.SessionService
import com.chuckiefan.somnipap.store.biz.service.SummaryService
import java.sql.Connection

/** 夜列表查询:夜行与该夜汇总拼装 */
class ListSessionsAction {
    /** 范围查询夜列表(日期升序,limit 截断) */
    fun list(conn: Connection, param: SessionRangeParam): List<SessionListItem> {
        val summaries = SummaryService()
        return SessionService().listByRange(conn, param).map { session ->
            val summary = session.id?.let { summaries.findBySession(conn, it) }
            DomainFactory.sessionListItem(session, summary)
        }
    }
}
