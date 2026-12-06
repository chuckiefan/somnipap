package com.chuckiefan.somnipap.resmed.biz.param

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import java.time.LocalDateTime

/** 单个数据文件的解析入参:已打开的读取门面、卡上相对路径、文件头起始时刻与文件类型 */
data class ParseInputParam(
    val reader: EdfFileReader,
    /** 卡上相对路径(未识别标签与趋势/事件来源的标注) */
    val relativePath: String,
    /** 文件头起始时刻(事件绝对时刻与趋势序列起点的基准) */
    val startedAt: LocalDateTime,
    /** 文件类型(决定查信号标签目录的哪张分表) */
    val kind: FileKind,
)
