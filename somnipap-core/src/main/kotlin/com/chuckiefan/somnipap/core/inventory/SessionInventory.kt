package com.chuckiefan.somnipap.core.inventory

import com.chuckiefan.somnipap.core.event.RespiratoryEvent
import com.chuckiefan.somnipap.core.summary.SessionSummary
import com.chuckiefan.somnipap.core.summary.TherapySettings
import com.chuckiefan.somnipap.core.trend.TrendSeries

/** 单个治疗夜的解析清单 */
data class SessionInventory(
    val session: TherapySession,
    /** 该夜参与装配的全部数据文件 */
    val files: List<ParsedFile>,
    /** 每夜汇总(STR);卡上没有该夜的统计时各项为空 */
    val summary: SessionSummary?,
    /** 当日治疗设置(随 STR 记录) */
    val settings: TherapySettings?,
    /** 各趋势通道序列的描述(PLD 2 秒趋势、BRP 波形、SAD 血氧等),样本经适配器按来源文件读取 */
    val trends: List<TrendSeries>,
    /** 呼吸事件(EVE)与陈-施周期(CSL) */
    val events: List<RespiratoryEvent>,
    /** 未识别的信号/事件标签:全部保留报告,不静默丢弃 */
    val unknownLabels: List<UnknownLabel>,
)
