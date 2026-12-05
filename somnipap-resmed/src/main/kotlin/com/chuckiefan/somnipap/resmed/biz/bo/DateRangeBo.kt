package com.chuckiefan.somnipap.resmed.biz.bo

import java.time.LocalDate

/** 某类文件在卡上的日期范围(按文件名时间戳的日期) */
data class DateRangeBo(val earliest: LocalDate, val latest: LocalDate)
