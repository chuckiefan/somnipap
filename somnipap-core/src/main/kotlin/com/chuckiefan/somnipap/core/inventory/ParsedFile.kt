package com.chuckiefan.somnipap.core.inventory

import java.time.LocalDateTime

/** 卡上数据文件的类型缩写 */
enum class FileKind {
    /** 每日汇总,全卡唯一 */
    STR,

    /** 低分辨率趋势(2 秒) */
    PLD,

    /** 高分辨率波形(25 Hz) */
    BRP,

    /** 血氧饱和度与脉率(需外接血氧仪) */
    SAD,

    /** 呼吸事件标注 */
    EVE,

    /** 陈-施呼吸周期标注 */
    CSL,
}

/** 参与装配的一个数据文件及其解析概要 */
data class ParsedFile(
    /** 卡上相对路径 */
    val path: String,
    val kind: FileKind,
    /** 文件名时间戳给出的开始时刻 */
    val startedAt: LocalDateTime,
    /** 数据记录条数 */
    val recordCount: Int,
    /** 同名 .crc 校验文件是否存在(crc 内容格式待实测,当前只做存在性检查) */
    val crcPresent: Boolean,
)
