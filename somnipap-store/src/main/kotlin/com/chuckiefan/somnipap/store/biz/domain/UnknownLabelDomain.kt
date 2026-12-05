package com.chuckiefan.somnipap.store.biz.domain

import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import java.time.LocalDateTime

/** unknown_label 表行 */
data class UnknownLabelDomain(
    val sessionId: Long,
    /** 标签所在文件的卡上相对路径 */
    val sourcePath: String,
    val kind: UnknownLabelKind,
    /** 信号标签的信号序号;事件文本为 -1 */
    val signalIndex: Int,
    /** 标签原文(设备本地化语言) */
    val label: String,
    val firstSeenAt: LocalDateTime,
)
