package com.chuckiefan.somnipap.resmed.biz.bo

import com.chuckiefan.somnipap.core.inventory.FileKind
import java.time.LocalDateTime

/** DATALOG 数据文件名解析结果 */
data class FileStampBo(
    val startedAt: LocalDateTime,
    val kind: FileKind,
)
