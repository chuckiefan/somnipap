package com.chuckiefan.somnipap.store.biz.param

import com.chuckiefan.somnipap.core.inventory.ParsedFile
import com.chuckiefan.somnipap.core.summary.SessionSummary
import com.chuckiefan.somnipap.core.summary.TherapySettings
import java.nio.file.Path

/** 单夜源内容指纹的计算入参 */
data class HashInputParam(
    /** 卡根目录(读文件内容) */
    val cardRoot: Path,
    /** 该夜参与的 DATALOG 文件(不含 STR 项) */
    val files: List<ParsedFile>,
    /** 该夜汇总(STR 记录摘要的来源);无汇总时为 null */
    val summary: SessionSummary?,
    /** 该夜治疗设置;STR 未携带时为 null */
    val settings: TherapySettings?,
)
