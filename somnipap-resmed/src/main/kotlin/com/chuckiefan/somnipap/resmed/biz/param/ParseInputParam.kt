package com.chuckiefan.somnipap.resmed.biz.param

import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import java.time.LocalDateTime

/** 单个数据文件的解析入参:已打开的读取门面、卡上相对路径与文件开始时刻 */
data class ParseInputParam(
    val reader: EdfFileReader,
    /** 卡上相对路径(未识别标签的来源标注) */
    val relativePath: String,
    /** 文件开始时刻(事件绝对时刻与趋势序列起点的基准) */
    val startedAt: LocalDateTime,
)
