package com.chuckiefan.somnipap.edf.biz.bo

/** 主头(前 256 字节)的解析结果;signalCount 含 EDF+ 标注通道 */
data class EdfMainHeaderBo(
    /** 类型标记是否为 EDF+(EDF+C 或 EDF+D) */
    val plus: Boolean,
    /** 患者字段原文 */
    val patient: String,
    /** 录制字段原文 */
    val recording: String,
    val start: EdfStartBo,
    /** 保留字段原文(192 起 44 字节);S10 数据文件在这里写类型标记 EDF */
    val reserved: String,
    /** 数据记录条数;记录数为 -1 的零记录文件按 0 条计 */
    val recordCount: Long,
    /** 单条数据记录时长(秒);纯标注文件为 0 */
    val recordDurationSeconds: Double,
    val headerSize: Int,
    val signalCount: Int,
)
