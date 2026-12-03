package com.chuckiefan.somnipap.store.biz.bo

import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import java.time.LocalDate

/** 单夜的未识别标签集合(doctor 报告使用) */
data class SessionUnknownLabelsBo(val sessionDate: LocalDate, val labels: List<UnknownLabel>)
