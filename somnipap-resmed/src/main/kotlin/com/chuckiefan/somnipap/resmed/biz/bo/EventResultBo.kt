package com.chuckiefan.somnipap.resmed.biz.bo

import com.chuckiefan.somnipap.core.event.RespiratoryEvent
import com.chuckiefan.somnipap.core.inventory.UnknownLabel

/** 单个标注文件(EVE/CSL)的解析结果 */
data class EventResultBo(
    val events: List<RespiratoryEvent>,
    val unknownLabels: List<UnknownLabel>,
)
