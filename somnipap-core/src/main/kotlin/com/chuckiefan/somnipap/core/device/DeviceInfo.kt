package com.chuckiefan.somnipap.core.device

/**
 * 设备标识。序列号取自 EDF 录制标识内嵌的 SRN 字段;型号与固件来自
 * Identification 文件,其结构待真实样本实测,缺省为 null。
 */
data class DeviceInfo(
    val serialNumber: String,
    val brand: String,
    val model: String? = null,
    val firmware: String? = null,
)
