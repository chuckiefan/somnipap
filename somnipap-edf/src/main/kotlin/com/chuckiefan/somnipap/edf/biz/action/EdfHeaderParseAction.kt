package com.chuckiefan.somnipap.edf.biz.action

import com.chuckiefan.somnipap.edf.biz.EdfFieldText
import com.chuckiefan.somnipap.edf.biz.bo.EdfMainHeaderBo
import com.chuckiefan.somnipap.edf.biz.bo.EdfStartBo
import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException

/**
 * EDF 主头解析:从头 256 字节取出版本、患者、录制、起始时刻与记录布局。
 * 字段位置与标准 EDF 相同:头部大小在 184、保留区在 192(EDF+ 的类型标记写在它的开头)、
 * 记录数在 236、记录时长在 244、信号数在 252。内容不合式时抛出 EdfReadException。
 */
class EdfHeaderParseAction {
    /** 解析主头 */
    fun parse(bytes: ByteArray): EdfMainHeaderBo {
        if (bytes.size < HEADER_SIZE) {
            throw EdfReadException("EDF 文件格式错误: 文件不足 $HEADER_SIZE 字节")
        }
        requireVersion(bytes)
        val signalCount = EdfFieldText.integer(bytes, SIGNAL_COUNT)
        val headerSize = EdfFieldText.integer(bytes, HEADER_BYTES)
        if (signalCount < 1 || headerSize != (signalCount + 1) * HEADER_SIZE) {
            throw EdfReadException("EDF 文件格式错误: 头部大小 $headerSize 与信号数 $signalCount 不符")
        }
        return EdfMainHeaderBo(
            plus = isPlus(bytes),
            patient = EdfFieldText.text(bytes, PATIENT),
            recording = EdfFieldText.text(bytes, RECORDING),
            start = start(bytes),
            reserved = EdfFieldText.text(bytes, RESERVED),
            recordCount = recordCount(bytes),
            recordDurationSeconds = recordDuration(bytes),
            headerSize = headerSize,
            signalCount = signalCount,
        )
    }

    /* 版本号须为 EDF 约定的左对齐 0,否则不是 EDF 家族文件 */
    private fun requireVersion(bytes: ByteArray) {
        if (EdfFieldText.text(bytes, VERSION) != VERSION_TEXT) {
            throw EdfReadException("EDF 文件格式错误: 版本号不是 EDF")
        }
    }

    /* 主头标记是否为 EDF+:EDF+C(连续)或 EDF+D(不连续) */
    private fun isPlus(bytes: ByteArray): Boolean {
        val marker = EdfFieldText.text(bytes, MARKER)
        return marker.startsWith(PLUS_CONTINUOUS) || marker.startsWith(PLUS_DISCONTINUOUS)
    }

    /* 记录数:-1 表示未知,实测的零记录文件只有文件头,按 0 条处理;其余负数不合式 */
    private fun recordCount(bytes: ByteArray): Long {
        val count = EdfFieldText.integer(bytes, RECORD_COUNT).toLong()
        if (count == UNKNOWN_RECORD_COUNT) {
            return 0L
        }
        if (count < 0) {
            throw EdfReadException("EDF 文件格式错误: 记录数为负: $count")
        }
        return count
    }

    /* 记录时长:零时长合法(纯标注文件),负数不合式 */
    private fun recordDuration(bytes: ByteArray): Double {
        val duration = EdfFieldText.decimal(bytes, RECORD_DURATION)
        if (duration < 0) {
            throw EdfReadException("EDF 文件格式错误: 记录时长为负: $duration")
        }
        return duration
    }

    /* 起始时刻:日期 dd.mm.yy 与时间 hh.mm.ss;两位年份大于 84 归 20 世纪,其余归 21 世纪 */
    private fun start(bytes: ByteArray): EdfStartBo {
        val date = DATE_PATTERN.matchEntire(EdfFieldText.text(bytes, START_DATE))
        val time = TIME_PATTERN.matchEntire(EdfFieldText.text(bytes, START_TIME))
        if (date == null || time == null) {
            throw EdfReadException("EDF 文件格式错误: 起始日期或时间不合式")
        }
        val (day, month, twoDigitYear) = date.destructured
        val (hour, minute, second) = time.destructured
        val year = twoDigitYear.toInt()
        val century = if (year > CENTURY_PIVOT) TWENTIETH_CENTURY else TWENTY_FIRST_CENTURY
        return EdfStartBo(
            year = century + year,
            month = month.toInt(),
            day = day.toInt(),
            hour = hour.toInt(),
            minute = minute.toInt(),
            second = second.toInt(),
        )
    }

    private companion object {
        const val HEADER_SIZE = 256

        /* 头部文本读出时已去掉填充空格,版本号比较用去掉空格后的 0 */
        const val VERSION_TEXT = "0"
        const val PLUS_CONTINUOUS = "EDF+C"
        const val PLUS_DISCONTINUOUS = "EDF+D"
        const val UNKNOWN_RECORD_COUNT = -1L
        const val CENTURY_PIVOT = 84
        const val TWENTIETH_CENTURY = 1900
        const val TWENTY_FIRST_CENTURY = 2000
        val VERSION = EdfFieldText.Field(0, 8, "版本号")
        val PATIENT = EdfFieldText.Field(8, 80, "患者字段")
        val RECORDING = EdfFieldText.Field(88, 80, "录制字段")
        val START_DATE = EdfFieldText.Field(168, 8, "起始日期")
        val START_TIME = EdfFieldText.Field(176, 8, "起始时间")
        val HEADER_BYTES = EdfFieldText.Field(184, 8, "头部大小")
        val MARKER = EdfFieldText.Field(192, 8, "类型标记")
        val RESERVED = EdfFieldText.Field(192, 44, "保留字段")
        val RECORD_COUNT = EdfFieldText.Field(236, 8, "记录数")
        val RECORD_DURATION = EdfFieldText.Field(244, 8, "记录时长")
        val SIGNAL_COUNT = EdfFieldText.Field(252, 4, "信号数")
        val DATE_PATTERN = Regex("(0[1-9]|[12]\\d|3[01])\\.(0[1-9]|1[0-2])\\.(\\d{2})")
        val TIME_PATTERN = Regex("([01]\\d|2[0-3])\\.([0-5]\\d)\\.([0-5]\\d)")
    }
}
