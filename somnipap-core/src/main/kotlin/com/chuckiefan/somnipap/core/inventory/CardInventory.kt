package com.chuckiefan.somnipap.core.inventory

import com.chuckiefan.somnipap.core.device.DeviceInfo

/** 全卡解析清单:适配器扫卡装配的完整产出,导入入库前的核对依据 */
data class CardInventory(
    val device: DeviceInfo,
    val sessions: List<SessionInventory>,
)
