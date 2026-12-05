package com.chuckiefan.somnipap.store.biz.service

import com.chuckiefan.somnipap.store.biz.bo.MinuteAggregateBo
import com.chuckiefan.somnipap.store.biz.domain.TrendMinuteDomain
import com.chuckiefan.somnipap.store.biz.mapper.TrendMinuteMapper
import com.chuckiefan.somnipap.store.biz.param.MinuteRangeParam
import java.sql.Connection

/** trend_minute 表服务:单表读写,只被 action 调用 */
class TrendMinuteService {
    private val mapper = TrendMinuteMapper()

    /** 整夜替换分钟行 */
    fun replaceSession(conn: Connection, sessionId: Long, rows: List<TrendMinuteDomain>) {
        mapper.replaceSession(conn, sessionId, rows)
    }

    /** 范围读取分钟聚合 */
    fun listByRange(conn: Connection, param: MinuteRangeParam): List<MinuteAggregateBo> = mapper.listByRange(conn, param)
}
