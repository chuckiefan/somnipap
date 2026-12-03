package com.chuckiefan.somnipap.store.biz.param

import com.chuckiefan.somnipap.core.inventory.CardInventory
import java.nio.file.Path

/** 一次全卡导入的入参 */
data class ImportParam(
    /** 卡根目录(哈希与归档复制的来源) */
    val cardRoot: Path,
    /** 适配器装配的全卡解析清单 */
    val inventory: CardInventory,
    /** 归档根目录 */
    val archiveDir: Path,
    /** 强制重扫:源哈希未变的夜也重跑合并(结果幂等,用于 --full) */
    val force: Boolean,
)
