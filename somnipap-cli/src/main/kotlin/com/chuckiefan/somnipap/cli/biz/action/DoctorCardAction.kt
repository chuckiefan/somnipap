package com.chuckiefan.somnipap.cli.biz.action

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.resmed.api.sdk.CardRetentionReader
import java.nio.file.Path
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** doctor 的卡侧体检:数据距过期(PLD 30 天、BRP 7 天)的剩余天数提醒 */
class DoctorCardAction {
    /** 渲染卡上保留期状况 */
    fun render(cardRoot: Path, today: LocalDate = LocalDate.now()): List<String> {
        val latest = CardRetentionReader().latestDates(cardRoot)
        val lines = ArrayList<String>()
        RETENTION_DAYS.forEach { (kind, retentionDays) ->
            latest[kind]?.let { date -> lines += lineOf(RetentionLine(kind, date, retentionDays), today) }
        }
        if (lines.isEmpty()) {
            lines += "卡目录 ${cardRoot.toAbsolutePath()}:未找到可识别的数据文件(目录不存在,或不是瑞思迈 S10 的卡)"
        }
        return lines
    }

    /* 单类型提醒行:临近过期(≤2 天)提示尽快导入;已超出保留期则明确告知可能已被清除 */
    private fun lineOf(line: RetentionLine, today: LocalDate): String {
        val age = ChronoUnit.DAYS.between(line.latestDate, today)
        val remaining = line.retentionDays - age
        val base = "${line.kind} 卡上最新数据 ${line.latestDate}"
        return when {
            remaining < 0 -> {
                "$base,已超出 ${line.retentionDays} 天保留期 ${-remaining} 天 — " +
                    "卡上这类数据可能已被清除;已导入的夜不受影响"
            }

            remaining <= WARN_DAYS -> "$base,距过期约 $remaining 天 — 即将过期,请尽快导入"

            else -> "$base,距过期约 $remaining 天"
        }
    }

    /* 提醒行的数据载体 */
    private data class RetentionLine(val kind: FileKind, val latestDate: LocalDate, val retentionDays: Long)

    private companion object {
        /* 卡上保留期(格式事实底册第 2 节);SAD 保留期待实测,不在此列 */
        val RETENTION_DAYS: Map<FileKind, Long> =
            mapOf(
                FileKind.PLD to 30L,
                FileKind.BRP to 7L,
            )

        /* 临近过期的提醒阈值 */
        const val WARN_DAYS = 2L
    }
}
