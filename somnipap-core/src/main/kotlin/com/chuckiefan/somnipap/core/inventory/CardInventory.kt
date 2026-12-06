package com.chuckiefan.somnipap.core.inventory

import com.chuckiefan.somnipap.core.device.DeviceInfo
import java.time.LocalDate

/** 全卡解析清单:适配器扫卡装配的完整产出,导入入库前的核对依据 */
data class CardInventory(
    val device: DeviceInfo,
    val sessions: List<SessionInventory>,
    /** 扫描到但不参与解析的非数据文件(校验文件、设备日志等),dry-run 时向用户呈现 */
    val skippedFiles: List<String> = emptyList(),
    /** STR 有记录但既无数据文件也无使用时长的治疗日,不成夜 */
    val idleSessionDates: List<LocalDate> = emptyList(),
)
