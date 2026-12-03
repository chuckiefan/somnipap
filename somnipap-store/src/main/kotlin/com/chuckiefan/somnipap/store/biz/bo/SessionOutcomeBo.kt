package com.chuckiefan.somnipap.store.biz.bo

import java.time.LocalDate

/** 单夜的导入结果动作 */
enum class ImportAction {
    /** 新夜首次入库 */
    IMPORTED,

    /** 已有夜数据刷新(源内容变化) */
    UPDATED,

    /** 源内容未变化,跳过 */
    SKIPPED,
}

/** 单夜的导入结果 */
data class SessionOutcomeBo(
    val sessionDate: LocalDate,
    val action: ImportAction,
    /** 该夜趋势样本行数(导入/刷新后) */
    val sampleRows: Long,
    /** 该夜事件行数 */
    val eventRows: Long,
    /** 该夜参与装配的文件数 */
    val fileCount: Int,
)
