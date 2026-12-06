package com.chuckiefan.somnipap.store.biz.param

import com.chuckiefan.somnipap.core.inventory.SessionInventory
import com.chuckiefan.somnipap.core.trend.TrendSeries
import java.nio.file.Path
import java.sql.Connection
import java.time.LocalDateTime

/** 单夜导入的入参 */
data class ImportSessionTargetParam(
    val connection: Connection,
    val deviceId: Long,
    val sessionInventory: SessionInventory,
    /** 该夜 DATALOG 文件哈希(相对路径 → 内容 SHA-256) */
    val fileHashes: Map<String, String>,
    /** 联合源哈希(跳过判定的依据) */
    val sourceHash: String,
    val cardRoot: Path,
    val archiveDir: Path,
    /** 设备序列号(归档目录名) */
    val serial: String,
    /** 数据时刻的 UTC 偏移(导入时刻的系统偏移) */
    val utcOffset: String,
    val importedAt: LocalDateTime,
    /** 强制重扫:源哈希未变也重跑合并 */
    val force: Boolean,
    /** 按序列读取样本:列表第 i 个元素是序列的第 i 个样本,缺失样本为 null */
    val sampleLoader: (TrendSeries) -> List<Double?>,
)
