package com.chuckiefan.somnipap.store.biz.param

import com.chuckiefan.somnipap.store.biz.domain.TrendSampleDomain

/** 分钟预聚合的重建入参(样本为该夜全部真相行) */
data class MinuteRegenParam(val sessionId: Long, val samples: List<TrendSampleDomain>)
