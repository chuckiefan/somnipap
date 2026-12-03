package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.query.EventPage
import com.chuckiefan.somnipap.core.query.EventQuery
import com.chuckiefan.somnipap.core.query.EventRecord
import com.chuckiefan.somnipap.store.biz.domain.EventDomain
import com.chuckiefan.somnipap.store.biz.param.EventListParam
import com.chuckiefan.somnipap.store.biz.service.DeviceService
import com.chuckiefan.somnipap.store.biz.service.EventService
import com.chuckiefan.somnipap.store.biz.service.SessionService
import java.sql.Connection
import java.time.LocalDateTime

/** 事件列表查询:limit 截断并回报事件总数 */
class EventListAction {
    /** 取该夜事件页;该夜不存在时返回空页 */
    fun page(conn: Connection, param: EventQuery): EventPage {
        val device = DeviceService().findLatest(conn) ?: return emptyPage(param.sessionDate)
        val session = SessionService().findByDate(conn, device.id, param.sessionDate) ?: return emptyPage(param.sessionDate)
        val sessionId = requireNotNull(session.id) { "夜行缺少主键" }
        val events = EventService()
        val total = events.countBySession(conn, sessionId, param.type).toInt()
        val rows =
            events.listBySession(conn, EventListParam(sessionId, param.type, param.limit, param.offset))
                .map { domain -> recordOf(session.startAt, domain) }
        val end = param.offset + rows.size
        return EventPage(param.sessionDate, total, total > end, rows, end.takeIf { total > end })
    }

    /* 空页 */
    private fun emptyPage(sessionDate: java.time.LocalDate): EventPage = EventPage(sessionDate, 0, false, emptyList())

    /* 事件记录:偏移换算回绝对时刻 */
    private fun recordOf(sessionStart: LocalDateTime?, domain: EventDomain): EventRecord {
        val start = requireNotNull(sessionStart) { "夜起点缺失,无法还原事件时刻" }
        return EventRecord(
            occurredAt = start.plusSeconds(domain.offsetSeconds),
            type = domain.type,
            durationSeconds = domain.durationSeconds,
        )
    }
}
