package com.chuckiefan.somnipap.resmed.api.sdk

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.resmed.biz.action.SdCardScanAction
import com.chuckiefan.somnipap.resmed.biz.bo.DateRangeBo
import com.chuckiefan.somnipap.resmed.biz.bo.ScannedFileBo
import com.chuckiefan.somnipap.resmed.biz.wrapper.SdCardFileWrapper
import java.nio.file.Path
import java.time.LocalDate

/** 卡上各类型数据的日期范围读取 */
class CardSpanReader {
    /** 各类型的最早与最新日期;卡上没有该类型时不在结果中 */
    fun dateRanges(cardRoot: Path): Map<FileKind, DateRangeBo> {
        val scan = SdCardScanAction(SdCardFileWrapper(cardRoot)).scan()
        val ranges = LinkedHashMap<FileKind, DateRangeBo>()
        scan.dataFiles.forEach { file -> record(ranges, file) }
        return ranges
    }

    /* 把单个文件的日期并入该类型的范围 */
    private fun record(ranges: MutableMap<FileKind, DateRangeBo>, file: ScannedFileBo) {
        val date = file.stamp.startedAt.toLocalDate()
        val current = ranges[file.stamp.kind]
        if (current == null) {
            ranges[file.stamp.kind] = DateRangeBo(date, date)
            return
        }
        ranges[file.stamp.kind] = DateRangeBo(minOf(current.earliest, date), maxOf(current.latest, date))
    }
}
