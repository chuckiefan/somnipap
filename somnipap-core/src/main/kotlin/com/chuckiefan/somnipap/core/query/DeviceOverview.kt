package com.chuckiefan.somnipap.core.query

import java.time.LocalDate
import java.time.LocalDateTime

/** 设备概况:标识与数据覆盖范围(序列号完整保存,对外呈现时的脱敏由展示层处理) */
data class DeviceOverview(
    val serialNumber: String,
    val brand: String,
    /** 型号与固件来自 Identification 文件,其结构待真实样本实测,缺省为 null */
    val model: String?,
    val firmware: String?,
    /** 数据覆盖范围:最早/最晚治疗日;库中无夜数据时为 null */
    val firstSessionDate: LocalDate?,
    val lastSessionDate: LocalDate?,
    val sessionCount: Int,
    /** 最近一次导入完成时刻 */
    val lastImportAt: LocalDateTime?,
)
