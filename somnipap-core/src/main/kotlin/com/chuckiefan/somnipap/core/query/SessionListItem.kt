package com.chuckiefan.somnipap.core.query

import java.time.LocalDate

/** 夜列表的一行:跨夜浏览与 period 统计共用的夜间概要 */
data class SessionListItem(
    /** 治疗日(正午切分) */
    val sessionDate: LocalDate,
    /** 使用时长(分钟,戴面罩);该夜无汇总记录时为 null */
    val durationMinutes: Double?,
    /** 呼吸暂停低通气指数;无汇总记录时为 null */
    val ahi: Double?,
    /** 漏气 95 分位(升/分);无汇总记录时为 null */
    val leak95p: Double?,
    /** 治疗压力中位数(厘米水柱);无汇总记录时为 null */
    val pressureMedian: Double?,
)
