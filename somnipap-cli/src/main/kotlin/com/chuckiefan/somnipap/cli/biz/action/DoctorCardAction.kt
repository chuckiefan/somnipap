package com.chuckiefan.somnipap.cli.biz.action

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.resmed.api.sdk.CardSpanReader
import java.nio.file.Path

/** doctor 的卡侧体检:如实报告卡上各类型数据的日期范围 */
class DoctorCardAction {
    /** 渲染卡上各类型数据的日期范围 */
    fun render(cardRoot: Path): List<String> {
        val ranges = CardSpanReader().dateRanges(cardRoot)
        val lines = ArrayList<String>()
        FileKind.entries
            .filter { kind -> ranges.containsKey(kind) }
            .forEach { kind ->
                val range = ranges.getValue(kind)
                lines += "$kind 卡上数据 ${range.earliest} ~ ${range.latest}"
            }
        if (lines.isEmpty()) {
            lines += "卡目录 ${cardRoot.toAbsolutePath()}:未找到可识别的数据文件(目录不存在,或不是瑞思迈 S10 的卡)"
        }
        return lines
    }
}
