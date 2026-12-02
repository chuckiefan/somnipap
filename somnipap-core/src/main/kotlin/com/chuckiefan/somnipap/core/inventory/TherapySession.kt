package com.chuckiefan.somnipap.core.inventory

import java.time.LocalDate

/**
 * 治疗夜:一次从戴上面罩到摘下的完整使用记录,以正午切分的治疗日为基本单元。
 * 治疗日从正午开始到次日正午结束,会话归属以数据文件开始时刻判定。
 */
data class TherapySession(
    /** 治疗日:开始时刻落在当日正午及之后,归属当日;正午之前归属前一日 */
    val sessionDate: LocalDate,
)
