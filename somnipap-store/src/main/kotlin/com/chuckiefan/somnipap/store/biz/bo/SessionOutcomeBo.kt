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
    /** 该夜主键(分钟聚合重建的定位依据) */
    val sessionId: Long,
    /** 该夜趋势样本行数(导入/刷新后) */
    val sampleRows: Long,
    /** 该夜事件行数 */
    val eventRows: Long,
    /** 该夜参与装配的文件数 */
    val fileCount: Int,
    /** 本轮从其他夜搬来的文件的原归属夜(分钟聚合需要重建) */
    val movedFromSessions: List<Long> = emptyList(),
)
