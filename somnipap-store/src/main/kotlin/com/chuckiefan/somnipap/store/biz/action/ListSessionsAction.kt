package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.query.SessionListItem
import com.chuckiefan.somnipap.store.biz.domain.SessionDomain
import com.chuckiefan.somnipap.store.biz.param.SessionRangeParam
import com.chuckiefan.somnipap.store.biz.service.SessionService
import com.chuckiefan.somnipap.store.biz.service.SummaryService
import java.sql.Connection

/** 夜列表查询:夜行与该夜汇总拼装 */
class ListSessionsAction {
    /** 范围查询夜列表(日期升序,limit 截断) */
    fun list(conn: Connection, param: SessionRangeParam): List<SessionListItem> {
        val sessions = SessionService()
        val summaries = SummaryService()
        return sessions.listByRange(conn, param).map { session -> itemOf(conn, summaries, session) }
    }

    /* 单夜概要 */
    private fun itemOf(conn: Connection, summaries: SummaryService, session: SessionDomain): SessionListItem {
        val summary = summaries.findBySession(conn, session.id ?: return rowOf(session, null))
        return rowOf(session, summary)
    }

    /* 行构造:时长取戴面罩时长(汇总缺失时退回夜行值) */
    private fun rowOf(session: SessionDomain, summary: com.chuckiefan.somnipap.store.biz.domain.SummaryDomain?): SessionListItem =
        SessionListItem(
            sessionDate = session.sessionDate,
            durationMinutes = summary?.maskOnMinutes ?: session.durationMinutes,
            ahi = summary?.ahi,
            leak95p = summary?.leak95p,
            pressureMedian = summary?.pressureMedian,
        )
}
