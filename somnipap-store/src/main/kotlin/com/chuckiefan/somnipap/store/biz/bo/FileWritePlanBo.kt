package com.chuckiefan.somnipap.store.biz.bo

import com.chuckiefan.somnipap.core.inventory.ParsedFile
import com.chuckiefan.somnipap.store.biz.domain.SourceFileDomain
import java.time.LocalDateTime

/** 单夜的文件写入计划 */
data class SessionFilePlanBo(
    /** 需要登记并写入的文件(新文件 + 内容变化的文件);existingId 非空表示复用登记行 */
    val writeTargets: List<FileWriteTargetBo>,
    /** 哈希未变的已登记文件(数据与登记行原样保留) */
    val keptFiles: List<SourceFileDomain>,
    /** 卡上已消失的登记文件数(保留期滚出;库内数据留存) */
    val agedOutCount: Int,
    /** 本轮从其他治疗夜搬来的文件的原归属夜(其分钟聚合需要重建) */
    val movedFromSessions: List<Long> = emptyList(),
    /** 夜起点是否前移(入卡文件里有比既有起点更早开始的文件);为真时入卡文件全部重写 */
    val basisChanged: Boolean = false,
    /** 本轮入卡文件的最早开始时刻(无数据文件时为 null) */
    val incomingStart: LocalDateTime? = null,
)

/** 单个待写入文件:existingId 非空时替换该文件的数据贡献 */
data class FileWriteTargetBo(val file: ParsedFile, val existingId: Long?)
