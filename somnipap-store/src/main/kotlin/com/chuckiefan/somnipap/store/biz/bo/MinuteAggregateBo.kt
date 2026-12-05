package com.chuckiefan.somnipap.store.biz.bo

import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.store.biz.domain.TrendTripletDomain

/** 一分钟的聚合结果:分钟序号与各通道三元组(该分钟无数据的通道不在表内) */
data class MinuteAggregateBo(val minute: Long, val triplets: Map<TrendChannel, TrendTripletDomain>)
