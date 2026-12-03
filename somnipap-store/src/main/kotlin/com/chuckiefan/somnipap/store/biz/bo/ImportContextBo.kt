package com.chuckiefan.somnipap.store.biz.bo

import com.chuckiefan.somnipap.store.biz.param.ImportSessionTargetParam
import java.time.LocalDateTime

/** 单夜导入的过程上下文:计划、时间跨度与落库位置一次装配,各写入步骤共用 */
data class ImportContextBo(
    val target: ImportSessionTargetParam,
    val plan: SessionFilePlanBo,
    /** 夜起点(各样本偏移的基准);无数据文件时为 null */
    val startAt: LocalDateTime?,
    /** 夜终点 */
    val endAt: LocalDateTime?,
    val sessionId: Long,
    /** 本夜动作:首次入库、刷新或跳过 */
    val action: ImportAction,
)
