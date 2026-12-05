package com.chuckiefan.somnipap.resmed.biz.bo

import java.time.LocalDate

/** 逐日装配的产出:成夜的治疗日表与未成夜的闲置治疗日(按 STR 记录顺序累积,组装清单时显式排序为升序) */
data class AccumulatedDaysBo(
    /** 治疗日 → 该日的装配累积 */
    val days: Map<LocalDate, SessionDayBo>,
    /** STR 有记录但既无数据文件也无使用时长的治疗日 */
    val idleDates: List<LocalDate>,
)
