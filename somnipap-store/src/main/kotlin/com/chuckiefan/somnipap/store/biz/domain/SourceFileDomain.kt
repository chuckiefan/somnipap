package com.chuckiefan.somnipap.store.biz.domain

import com.chuckiefan.somnipap.core.inventory.FileKind
import java.time.LocalDateTime

/** source_file 表行:id 为 null 表示待插入的新行;sessionId 为 null 表示全卡级文件(STR.edf) */
data class SourceFileDomain(
    val id: Long?,
    val deviceId: Long,
    val sessionId: Long?,
    val relativePath: String,
    val kind: FileKind,
    val contentHash: String,
    /** 文件名时间戳给出的开始时刻;全卡级 STR 文件为 null */
    val startedAt: LocalDateTime?,
    val recordCount: Int?,
    /** 采样率(赫兹);趋势文件由采样间隔换算,标注与汇总文件为 null */
    val sampleRateHz: Double?,
    /** 参与装配的通道/事件类型名清单(逗号分隔) */
    val channels: String?,
    /** 同名 .crc 校验文件是否存在(crc 内容格式待实测,当前只做存在性检查) */
    val crcPresent: Boolean,
    /** 归档文件路径(相对归档根目录) */
    val archivePath: String,
    val bytes: Long,
    val importedAt: LocalDateTime,
)
