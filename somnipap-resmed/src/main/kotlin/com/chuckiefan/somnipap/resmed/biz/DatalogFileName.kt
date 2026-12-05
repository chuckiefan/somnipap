package com.chuckiefan.somnipap.resmed.biz

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.resmed.biz.bo.FileStampBo
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.text.MatchResult

/** 解析 DATALOG 数据文件名:`yyyymmdd_hhmmss_类型.edf`(格式事实底册第 2 节) */
object DatalogFileName {
    private val NAME_PATTERN = Regex("(\\d{4})(\\d{2})(\\d{2})_(\\d{2})(\\d{2})(\\d{2})_([A-Z]+)\\.edf$")

    /* 正则分组索引:1-6 依次为年月日时分秒,7 为类型缩写 */
    private const val GROUP_YEAR = 1
    private const val GROUP_MONTH = 2
    private const val GROUP_DAY = 3
    private const val GROUP_HOUR = 4
    private const val GROUP_MINUTE = 5
    private const val GROUP_SECOND = 6
    private const val GROUP_KIND = 7

    /** 解析文件名;非数据文件返回 null——时间戳不合式、类型缩写未知或日历上无效(如 2 月 30 日) */
    fun parse(fileName: String): FileStampBo? {
        val match = NAME_PATTERN.matchEntire(fileName) ?: return null
        val kind = FileKind.entries.firstOrNull { it.name == match.groupValues[GROUP_KIND] } ?: return null
        return startedAtOf(match)?.let { FileStampBo(it, kind) }
    }

    /* 时间戳构造;日历上无效(2 月 30 日、25 时等)返回 null */
    private fun startedAtOf(match: MatchResult): LocalDateTime? = runCatching {
        LocalDateTime.of(
            match.groupValues[GROUP_YEAR].toInt(),
            match.groupValues[GROUP_MONTH].toInt(),
            match.groupValues[GROUP_DAY].toInt(),
            match.groupValues[GROUP_HOUR].toInt(),
            match.groupValues[GROUP_MINUTE].toInt(),
            match.groupValues[GROUP_SECOND].toInt(),
        )
    }.getOrNull()
}

/** 治疗日正午切分:治疗日从正午到次日正午(格式事实底册第 3 节) */
object NoonSplit {
    /* 治疗日的切分点:正午 */
    private const val NOON_HOUR = 12

    /** 数据文件开始时刻归属的治疗日:正午及之后归当日,正午之前归前一日 */
    fun sessionDateOf(startedAt: LocalDateTime): LocalDate {
        val date = startedAt.toLocalDate()
        return if (startedAt.hour >= NOON_HOUR) date else date.minusDays(1)
    }
}
