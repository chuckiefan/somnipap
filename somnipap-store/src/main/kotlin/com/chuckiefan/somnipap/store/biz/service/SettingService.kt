package com.chuckiefan.somnipap.store.biz.service

import com.chuckiefan.somnipap.store.biz.domain.SettingDomain
import com.chuckiefan.somnipap.store.biz.mapper.SettingMapper
import java.sql.Connection

/** therapy_setting 表服务:单表读写,只被 action 调用 */
class SettingService {
    private val mapper = SettingMapper()

    /** 按夜取设置 */
    fun findBySession(conn: Connection, sessionId: Long): SettingDomain? = mapper.findBySession(conn, sessionId)

    /** 整行替换(该夜无设置数据时不调用,保留既有行) */
    fun replace(conn: Connection, domain: SettingDomain) {
        mapper.replace(conn, domain)
    }
}
