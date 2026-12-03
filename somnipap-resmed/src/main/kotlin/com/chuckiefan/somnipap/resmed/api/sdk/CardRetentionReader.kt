package com.chuckiefan.somnipap.resmed.api.sdk

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.resmed.biz.action.SdCardScanAction
import com.chuckiefan.somnipap.resmed.biz.bo.ScannedFileBo
import com.chuckiefan.somnipap.resmed.biz.wrapper.SdCardFileWrapper
import java.nio.file.Path
import java.time.LocalDate

/**
 * 卡上数据保留期读取:各文件类型最新文件的日期,doctor 命令据此提醒
 * 数据距过期(PLD 30 天、BRP 7 天,格式事实底册第 2 节)的剩余天数。
 */
class CardRetentionReader {
    /** 各类型在卡上最新文件的日期(卡上无该类型时不在结果中) */
    fun latestDates(cardRoot: Path): Map<FileKind, LocalDate> {
        val scan = SdCardScanAction(SdCardFileWrapper(cardRoot)).scan()
        val latest = LinkedHashMap<FileKind, LocalDate>()
        scan.dataFiles.forEach { file -> record(latest, file) }
        return latest
    }

    /* 记录该类型的最新日期 */
    private fun record(latest: MutableMap<FileKind, LocalDate>, file: ScannedFileBo) {
        val date = file.stamp.startedAt.toLocalDate()
        val current = latest[file.stamp.kind]
        if (current == null || date.isAfter(current)) {
            latest[file.stamp.kind] = date
        }
    }
}
