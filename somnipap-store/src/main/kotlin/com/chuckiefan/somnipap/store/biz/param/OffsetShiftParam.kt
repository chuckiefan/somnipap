package com.chuckiefan.somnipap.store.biz.param

/** 整夜偏移平移入参:夜起点前移时,该夜留存行的 offset_s 统一加上 [deltaSeconds] */
data class OffsetShiftParam(val sessionId: Long, val deltaSeconds: Long)
