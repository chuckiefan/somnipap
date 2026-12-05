package com.chuckiefan.somnipap.store.biz.bo

/** 设备标识载荷(导入管道内部传递) */
data class DeviceIdentityBo(
    val serial: String,
    val brand: String,
    /** 型号与固件待 Identification 实测后接入,当前恒为 null */
    val model: String? = null,
    val firmware: String? = null,
)
