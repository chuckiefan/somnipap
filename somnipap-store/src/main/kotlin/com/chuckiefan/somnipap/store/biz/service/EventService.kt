package com.chuckiefan.somnipap.store.biz.service

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.store.biz.domain.EventDomain
import com.chuckiefan.somnipap.store.biz.mapper.EventMapper
import com.chuckiefan.somnipap.store.biz.param.EventBatchParam
import java.sql.Connection

/** respiratory_event 表服务:单表读写,只被 action 调用 */
class EventService {
    private val mapper = EventMapper()

    /** 按来源文件删除(单文件替换) */
    fun deleteByFile(conn: Connection, fileId: Long) {
        mapper.deleteByFile(conn, fileId)
    }

    /** 按夜列出事件 */
    fun listBySession(conn: Connection, sessionId: Long, type: RespiratoryEventType?): List<EventDomain> =
        mapper.listBySession(conn, sessionId, type)

    /** 按夜计数 */
    fun countBySession(conn: Connection, sessionId: Long, type: RespiratoryEventType?): Long = mapper.countBySession(conn, sessionId, type)

    /** 批量写入单文件的事件 */
    fun insertBatch(conn: Connection, param: EventBatchParam) {
        mapper.insertBatch(conn, param)
    }
}
