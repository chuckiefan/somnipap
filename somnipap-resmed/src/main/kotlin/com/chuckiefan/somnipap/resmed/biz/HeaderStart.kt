package com.chuckiefan.somnipap.resmed.biz

import com.chuckiefan.somnipap.edf.api.model.EdfStartDateTime
import java.time.LocalDateTime

/**
 * 文件头起始时刻:年月日时分秒拼成本地时刻。
 * EDF 头不带时区,保持设备本地时间原样;趋势序列起点、事件绝对时刻与
 * STR 记录起始时刻都以它为基准。
 */
object HeaderStart {
    /** 头起始日期时间 → 本地时刻(亚秒部分按契约舍去) */
    fun localDateTimeOf(startAt: EdfStartDateTime): LocalDateTime = LocalDateTime.of(
        startAt.year,
        startAt.month,
        startAt.day,
        startAt.hour,
        startAt.minute,
        startAt.second,
    )
}
