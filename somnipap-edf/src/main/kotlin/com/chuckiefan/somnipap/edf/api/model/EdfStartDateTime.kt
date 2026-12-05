package com.chuckiefan.somnipap.edf.api.model

/**
 * 录制起始时间,取自文件头。EDF 头部不带时区信息,这里保持设备本地时间原样,
 * 时区归一(如正午切分)由上层模块处理。
 */
data class EdfStartDateTime(
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
    val second: Int,
    /** 亚秒毫秒部分;普通 EDF 恒为 0,EDF+ 可为非零 */
    val millisecond: Int,
)
