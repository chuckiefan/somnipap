package com.chuckiefan.somnipap.core.query

import com.chuckiefan.somnipap.core.summary.TherapySettings
import java.time.LocalDate

/** 某一治疗日的治疗设置 */
data class TherapySettingsAt(
    /** 治疗日(正午切分) */
    val sessionDate: LocalDate,
    val settings: TherapySettings,
)
