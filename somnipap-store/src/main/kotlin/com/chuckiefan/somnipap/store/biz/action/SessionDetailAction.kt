package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.query.SessionDetail
import com.chuckiefan.somnipap.store.biz.domain.SessionDomain
import com.chuckiefan.somnipap.store.biz.factory.DomainFactory
import com.chuckiefan.somnipap.store.biz.service.DeviceService
import com.chuckiefan.somnipap.store.biz.service.SessionService
import com.chuckiefan.somnipap.store.biz.service.SettingService
import com.chuckiefan.somnipap.store.biz.service.SourceFileService
import com.chuckiefan.somnipap.store.biz.service.SummaryService
import com.chuckiefan.somnipap.store.biz.service.UnknownLabelService
import java.sql.Connection
import java.time.LocalDate

/** 单夜详情查询 */
class SessionDetailAction {
    /** 取单夜详情;无设备或该夜不存在时返回 null */
    fun detail(conn: Connection, sessionDate: LocalDate): SessionDetail? {
        val device = DeviceService().findLatest(conn) ?: return null
        val session = SessionService().findByDate(conn, device.id, sessionDate) ?: return null
        return detailOf(conn, session)
    }

    /* 详情拼装 */
    private fun detailOf(conn: Connection, session: SessionDomain): SessionDetail {
        val sessionId = requireNotNull(session.id) { "夜行缺少主键" }
        val summary = SummaryService().findBySession(conn, sessionId)
        return SessionDetail(
            sessionDate = session.sessionDate,
            startAt = session.startAt,
            endAt = session.endAt,
            utcOffset = session.utcOffset,
            durationMinutes = summary?.maskOnMinutes ?: session.durationMinutes,
            summary = DomainFactory.sessionSummary(summary),
            settings = DomainFactory.therapySettings(SettingService().findBySession(conn, sessionId)),
            fileCount = SourceFileService().countBySession(conn, sessionId).toInt(),
            unknownLabelCount = UnknownLabelService().countBySession(conn, sessionId).toInt(),
        )
    }
}
