package com.chuckiefan.somnipap.store.biz.param

import java.time.LocalDateTime

/** 未识别标签组的来源信息(夜、来源文件与首次见到时刻) */
data class LabelSourceParam(val sessionId: Long, val sourcePath: String, val seenAt: LocalDateTime)
