package com.chuckiefan.somnipap.store.biz.param

/** 分钟聚合行范围查询参数(分钟序号闭区间) */
data class MinuteRangeParam(val sessionId: Long, val fromMinute: Long, val toMinute: Long)
