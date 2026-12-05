package com.chuckiefan.somnipap.core.query

import com.chuckiefan.somnipap.core.summary.SessionSummary
import com.chuckiefan.somnipap.core.summary.TherapySettings
import java.time.LocalDate
import java.time.LocalDateTime

/** 单夜详情:全部汇总指标、治疗设置与数据概况 */
data class SessionDetail(
    /** 治疗日(正午切分) */
    val sessionDate: LocalDate,
    /** 数据开始时刻(该夜最早的样本/事件时刻);无数据文件时为 null */
    val startAt: LocalDateTime?,
    /** 数据结束时刻(最晚样本/事件的覆盖终点) */
    val endAt: LocalDateTime?,
    /** 数据时刻的 UTC 偏移(如 "+08:00");导入时刻的系统偏移 */
    val utcOffset: String?,
    /** 使用时长(分钟,戴面罩);无汇总记录时为 null */
    val durationMinutes: Double?,
    /** 全部汇总指标 */
    val summary: SessionSummary?,
    /** 当日治疗设置;STR 未携带时为 null */
    val settings: TherapySettings?,
    /** 该夜参与装配的数据文件数 */
    val fileCount: Int,
    /** 该夜未识别标签数 */
    val unknownLabelCount: Int,
)
