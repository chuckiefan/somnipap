package com.chuckiefan.somnipap.store.biz.param

import java.time.LocalDate

/** 夜列表范围查询参数(from/to 闭区间,任一端可省) */
data class SessionRangeParam(val deviceId: Long, val from: LocalDate?, val to: LocalDate?, val limit: Int)
