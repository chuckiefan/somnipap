package com.chuckiefan.somnipap.store.biz

import com.chuckiefan.somnipap.store.biz.param.OffsetShiftParam
import java.sql.Connection
import java.sql.SQLException

/**
 * 整夜平移偏移:把某夜全部数据行的 offset_s 统一加上平移量。
 * 夜起点前移(补入更早开始的文件)时,已滚出卡外、无法重新解析的留存行靠它对齐新基准。
 * 先把整夜行挪到停靠区再统一落位:单条 UPDATE 逐行改主键时,前一行的新值会撞上后一行的旧值。
 */
internal fun Connection.shiftOffsets(table: String, shift: OffsetShiftParam) {
    try {
        updateOffsets(table, shift.sessionId, PARK_OFFSET)
        updateOffsets(table, shift.sessionId, shift.deltaSeconds - PARK_OFFSET)
    } catch (e: SQLException) {
        throw translateSql("$table 偏移平移", e)
    }
}

/* 单步平移:step 为本次加到 offset_s 上的带符号增量 */
private fun Connection.updateOffsets(table: String, sessionId: Long, step: Long) {
    prepareStatement("UPDATE $table SET offset_s = offset_s + ? WHERE session_id = ?").use { statement ->
        statement.setLong(1, step)
        statement.setLong(2, sessionId)
        statement.executeUpdate()
    }
}

/* 停靠区起点:真实夜内偏移远小于 10 亿秒 */
private const val PARK_OFFSET = 1_000_000_000L
