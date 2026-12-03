package com.chuckiefan.somnipap.store.biz.service

import com.chuckiefan.somnipap.store.biz.bo.SessionStatsBo
import com.chuckiefan.somnipap.store.biz.domain.SessionDomain
import com.chuckiefan.somnipap.store.biz.mapper.SessionMapper
import com.chuckiefan.somnipap.store.biz.param.SessionCoreParam
import com.chuckiefan.somnipap.store.biz.param.SessionRangeParam
import java.sql.Connection
import java.time.LocalDate

/** session 表服务:单表读写,只被 action 调用 */
class SessionService {
    private val mapper = SessionMapper()

    /** 按主键取 */
    fun findById(conn: Connection, id: Long): SessionDomain? = mapper.findById(conn, id)

    /** 按设备与治疗日取 */
    fun findByDate(conn: Connection, deviceId: Long, sessionDate: LocalDate): SessionDomain? =
        mapper.findByDate(conn, deviceId, sessionDate)

    /** 范围取夜列表 */
    fun listByRange(conn: Connection, param: SessionRangeParam): List<SessionDomain> = mapper.listByRange(conn, param)

    /** 最新治疗夜(date 为空的设置查询用) */
    fun findLatest(conn: Connection, deviceId: Long): SessionDomain? = mapper.findLatest(conn, deviceId)

    /** 设备聚合统计 */
    fun stats(conn: Connection, deviceId: Long): SessionStatsBo = mapper.stats(conn, deviceId)

    /** 插入新夜 */
    fun insert(conn: Connection, domain: SessionDomain): Long = mapper.insert(conn, domain)

    /** 更新核心列 */
    fun updateCore(conn: Connection, id: Long, param: SessionCoreParam) {
        mapper.updateCore(conn, id, param)
    }
}
