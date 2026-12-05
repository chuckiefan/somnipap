package com.chuckiefan.somnipap.store.biz.bo

import java.time.LocalDateTime

/** 一次全卡导入的报告 */
data class ImportReportBo(
    val serial: String,
    /** 逐夜结果,按治疗日排序 */
    val sessions: List<SessionOutcomeBo>,
    val importedAt: LocalDateTime,
)
