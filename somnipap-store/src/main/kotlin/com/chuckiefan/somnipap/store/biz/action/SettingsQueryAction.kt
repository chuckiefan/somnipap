package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.query.TherapySettingsAt
import com.chuckiefan.somnipap.store.biz.domain.SessionDomain
import com.chuckiefan.somnipap.store.biz.factory.DomainFactory
import com.chuckiefan.somnipap.store.biz.param.SessionRangeParam
import com.chuckiefan.somnipap.store.biz.service.DeviceService
import com.chuckiefan.somnipap.store.biz.service.SessionService
import com.chuckiefan.somnipap.store.biz.service.SettingService
import java.sql.Connection
import java.time.LocalDate

/** 治疗设置查询:date 为空取最新夜 */
class SettingsQueryAction {
    /** 取某夜(或最新夜)的治疗设置;无设备或查不到时返回 null */
    fun settings(conn: Connection, sessionDate: LocalDate?): TherapySettingsAt? {
        val session = sessionOf(conn, sessionDate) ?: return null
        val settings = settingsOf(conn, session) ?: return null
        return TherapySettingsAt(session.sessionDate, settings)
    }

    /* 目标夜:date 为空取最新夜 */
    private fun sessionOf(conn: Connection, sessionDate: LocalDate?): SessionDomain? {
        val device = DeviceService().findLatest(conn) ?: return null
        return if (sessionDate == null) {
            SessionService().listByRange(conn, SessionRangeParam(device.id, null, null, 1)).firstOrNull()
        } else {
            SessionService().findByDate(conn, device.id, sessionDate)
        }
    }

    /* 该夜设置 */
    private fun settingsOf(conn: Connection, session: SessionDomain): com.chuckiefan.somnipap.core.summary.TherapySettings? =
        DomainFactory.therapySettings(SettingService().findBySession(conn, requireNotNull(session.id) { "夜行缺少主键" }))
}
