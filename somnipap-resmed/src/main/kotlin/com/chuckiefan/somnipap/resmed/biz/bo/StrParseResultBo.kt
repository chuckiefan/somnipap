package com.chuckiefan.somnipap.resmed.biz.bo

/** STR 文件的解析产出:序列号与逐日汇总 */
data class StrParseResultBo(val serial: String, val days: List<DailySummaryBo>)
