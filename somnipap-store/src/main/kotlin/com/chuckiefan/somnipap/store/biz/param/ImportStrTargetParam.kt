package com.chuckiefan.somnipap.store.biz.param

import java.nio.file.Path
import java.sql.Connection
import java.time.LocalDateTime

/** 全卡级 STR 文件登记的入参 */
data class ImportStrTargetParam(
    val connection: Connection,
    val deviceId: Long,
    /** 卡根目录(哈希与归档复制) */
    val cardRoot: Path,
    /** 归档根目录 */
    val archiveDir: Path,
    /** 设备序列号(归档目录名) */
    val serial: String,
    val importedAt: LocalDateTime,
)
