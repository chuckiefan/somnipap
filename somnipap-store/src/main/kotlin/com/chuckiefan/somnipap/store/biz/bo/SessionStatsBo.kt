package com.chuckiefan.somnipap.store.biz.bo

import java.time.LocalDate

/** session 表聚合统计:设备概况使用 */
data class SessionStatsBo(val sessionCount: Long, val firstDate: LocalDate?, val lastDate: LocalDate?)
