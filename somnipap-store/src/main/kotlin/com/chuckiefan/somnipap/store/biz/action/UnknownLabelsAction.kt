package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.store.biz.bo.SessionUnknownLabelsBo
import com.chuckiefan.somnipap.store.biz.service.SessionService
import com.chuckiefan.somnipap.store.biz.service.UnknownLabelService
import java.sql.Connection
import java.time.LocalDate

/** 未识别标签查询(doctor 报告):按夜归组 */
class UnknownLabelsAction {
    /** 全部未识别标签按夜归组(日期升序) */
    fun list(conn: Connection): List<SessionUnknownLabelsBo> {
        val sessions = SessionService()
        val byDate = LinkedHashMap<LocalDate, MutableList<UnknownLabel>>()
        UnknownLabelService().listAll(conn).forEach { domain ->
            val date = dateOf(sessions, conn, domain.sessionId) ?: return@forEach
            byDate
                .getOrPut(date) { ArrayList() }
                .add(
                    UnknownLabel(
                        sourceFile = domain.sourcePath,
                        kind = domain.kind,
                        signalIndex = domain.signalIndex.takeIf { it >= 0 },
                        label = domain.label,
                    ),
                )
        }
        return byDate.map { (date, labels) -> SessionUnknownLabelsBo(date, labels) }.sortedBy { it.sessionDate }
    }

    /* 夜主键换算治疗日 */
    private fun dateOf(sessions: SessionService, conn: Connection, sessionId: Long): LocalDate? =
        sessions.findById(conn, sessionId)?.sessionDate
}
