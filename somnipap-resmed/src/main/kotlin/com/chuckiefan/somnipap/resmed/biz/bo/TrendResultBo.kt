package com.chuckiefan.somnipap.resmed.biz.bo

import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.trend.TrendSeries

/** 单个趋势文件(PLD/BRP/SAD)的解析结果 */
data class TrendResultBo(
    val trends: List<TrendSeries>,
    val unknownLabels: List<UnknownLabel>,
)
