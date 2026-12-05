package com.chuckiefan.somnipap.store.biz.domain

import java.time.LocalDateTime

/** device 表行 */
data class DeviceDomain(
    val id: Long,
    val serial: String,
    val brand: String,
    /** 型号与固件待 Identification 实测后入库,当前恒为 null */
    val model: String?,
    val firmware: String?,
    val firstSeenAt: LocalDateTime,
    val lastImportAt: LocalDateTime?,
)
