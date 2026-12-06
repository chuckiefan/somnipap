package com.chuckiefan.somnipap.store.biz.param

import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.trend.TrendSeries
import java.nio.file.Path

/** 一次全卡导入的入参 */
data class ImportParam(
    /** 卡根目录(哈希与归档复制的来源) */
    val cardRoot: Path,
    /** 适配器装配的全卡解析清单 */
    val inventory: CardInventory,
    /** 归档目录(原始文件双轨留底),导入开始时创建 */
    val archiveDir: Path,
    /** 强制重扫:源哈希未变的夜也重跑合并(结果幂等,用于 --full) */
    val force: Boolean = false,
    /** 按序列读取样本:列表第 i 个元素是序列的第 i 个样本,缺失样本为 null */
    val sampleLoader: (TrendSeries) -> List<Double?>,
)
