package com.chuckiefan.somnipap.cli.biz.action

import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.ParsedFile
import com.chuckiefan.somnipap.core.inventory.SessionInventory
import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * 清单渲染:dry-run 的逐夜清单,如实呈现每夜的文件构成与使用时长、未识别标签、
 * 跳过的非数据文件与未成夜的无使用治疗日(纯函数,便于测试)。
 */
class RenderInventoryAction {
    /** 依次输出四段:头部行、逐夜行(夜后紧跟未识别标签行)、跳过行(有跳过时)、闲置行 */
    fun render(inventory: CardInventory): List<String> {
        val lines = ArrayList<String>()
        lines += headerLine(inventory)
        inventory.sessions.forEach { session ->
            lines += nightLine(session)
            lines += unknownLines(session.unknownLabels)
        }
        skippedLine(inventory.skippedFiles)?.let { lines += it }
        lines += idleLine(inventory.idleSessionDates)
        return lines
    }

    /* 设备头与夜数总览;没有治疗夜时不带日期范围 */
    private fun headerLine(inventory: CardInventory): String {
        val first = inventory.sessions.firstOrNull()?.session?.sessionDate
        val last = inventory.sessions.lastOrNull()?.session?.sessionDate
        return "设备:${inventory.device.brand} 序列号 ${inventory.device.serialNumber}" +
            ",治疗夜 ${inventory.sessions.size} 夜${rangeText(first, last)}"
    }

    private fun rangeText(first: LocalDate?, last: LocalDate?): String = if (first != null && last != null) {
        "($first ~ $last)"
    } else {
        ""
    }

    /* 单夜一行:数据文件构成、空段数、使用时长、AHI、趋势段数、事件数与未识别数 */
    private fun nightLine(session: SessionInventory): String {
        val dataFiles = session.files.filter { it.kind != FileKind.STR }
        val composition = FileKind.entries
            .filter { it != FileKind.STR }
            .mapNotNull { kind -> compositionPart(kind, dataFiles) }
            .joinToString(KIND_SEPARATOR)
        return "${session.session.sessionDate}  文件 ${dataFiles.size}($composition${emptyText(session.files)})" +
            "  使用 ${minutesText(session.summary?.maskOnMinutes)} min" +
            "  AHI ${session.summary?.ahi ?: MISSING}" +
            "  趋势 ${session.trends.size} 段  事件 ${session.events.size}" +
            "  未识别 ${session.unknownLabels.size}"
    }

    /* 类型构成的一段:该类型出现时是 类型×数量,不出现时为 null */
    private fun compositionPart(kind: FileKind, files: List<ParsedFile>): String? {
        val count = files.count { it.kind == kind }
        if (count == 0) {
            return null
        }
        return "${kind.name}×$count"
    }

    /* 空段段尾:该夜 recordCount 为 0 的文件数大于 0 时出现 */
    private fun emptyText(files: List<ParsedFile>): String {
        val empty = files.count { it.recordCount == 0 }
        if (empty == 0) {
            return ""
        }
        return ";空段 $empty"
    }

    /* 使用时长:四舍五入到整数分钟;缺失时是占位符 */
    private fun minutesText(maskOnMinutes: Double?): String = maskOnMinutes?.roundToInt()?.toString() ?: MISSING

    /* 未识别标签:按(种类, 标签)去重,保留首次出现的来源文件,按首次出现的先后排序 */
    private fun unknownLines(labels: List<UnknownLabel>): List<String> {
        val seen = HashSet<Pair<UnknownLabelKind, String>>()
        val lines = ArrayList<String>()
        labels.forEach { label ->
            if (seen.add(label.kind to label.label)) {
                lines += "    未识别 ${label.kind.name.lowercase()} \"${label.label}\"(${label.sourceFile})"
            }
        }
        return lines
    }

    /* 跳过的非数据文件:按扩展名汇总成一行,没有跳过时不出行 */
    private fun skippedLine(skippedFiles: List<String>): String? {
        if (skippedFiles.isEmpty()) {
            return null
        }
        val counts = skippedFiles.groupingBy(::extensionOf).eachCount()
        val ordered = counts.keys.sortedWith(compareBy({ it == NO_EXTENSION }, { it }))
        return ordered.joinToString(KIND_SEPARATOR) { extension -> "$extension ×${counts.getValue(extension)}" }
            .let { "$SKIPPED_PREFIX$it" }
    }

    /* 扩展名:文件名最后一个点之后的部分(含点,转小写);没有点的归无扩展名 */
    private fun extensionOf(path: String): String {
        val name = path.substringAfterLast(FILE_NAME_SEPARATOR)
        val dot = name.lastIndexOf('.')
        if (dot < 0) {
            return NO_EXTENSION
        }
        return name.substring(dot).lowercase()
    }

    /* 末尾:未成夜的无使用治疗日数量 */
    private fun idleLine(idleSessionDates: List<LocalDate>): String = "未成夜的无使用治疗日 ${idleSessionDates.size} 天"

    private companion object {
        const val MISSING = "-"

        const val KIND_SEPARATOR = "/"

        const val SKIPPED_PREFIX = "跳过非数据文件:"

        const val NO_EXTENSION = "(无扩展名)"

        const val FILE_NAME_SEPARATOR = "/"
    }
}
