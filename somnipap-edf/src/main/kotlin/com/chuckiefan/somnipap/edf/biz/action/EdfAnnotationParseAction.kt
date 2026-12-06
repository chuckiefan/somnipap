package com.chuckiefan.somnipap.edf.biz.action

import com.chuckiefan.somnipap.edf.biz.bo.EdfAnnotationBo
import com.chuckiefan.somnipap.edf.biz.bo.EdfFileBo
import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException

/**
 * EDF+ 标注(TAL)解析:取出每条数据记录里全部标注通道的字节,拆成标注清单。
 * 每条记录的首条标注是时间基准标注,不进入清单;起始与时长以秒为单位,相对录制起点。
 * 首条不是时间基准标注的记录不合式,整份文件拒收,不静默丢弃标注正文。
 */
class EdfAnnotationParseAction {
    /** 解析整个文件的标注 */
    fun parseAll(file: EdfFileBo): List<EdfAnnotationBo> =
        (0L until file.main.recordCount).flatMap { record -> parse(recordBytes(file, record)) }

    /** 解析一条记录的标注字节;首条须为时间基准标注,不进入结果;记录没有标注时为空 */
    fun parse(bytes: ByteArray): List<EdfAnnotationBo> {
        val sentences = sentences(bytes)
        if (sentences.isEmpty()) {
            return emptyList()
        }
        requireTimekeeping(sentences.first())
        return sentences.drop(1).map { annotation(it) }
    }

    /* 记录首条须为时间基准标注(有起始、无时长、无文本);否则是文件不合式 */
    private fun requireTimekeeping(first: ByteArray) {
        val head = annotation(first)
        if (head.durationSeconds != null || head.text.isNotEmpty()) {
            throw EdfReadException("EDF+ 标注格式错误: 记录的首条标注不是时间基准标注")
        }
    }

    /* 第 record 条记录里全部标注通道的字节,按信号顺序拼接 */
    private fun recordBytes(file: EdfFileBo, record: Long): ByteArray {
        val recordStart = (file.main.headerSize + record * file.recordSize).toInt()
        val bytes = ByteArray(file.annotationSignals.sumOf { it.length })
        var cursor = 0
        file.annotationSignals.forEach { span ->
            val from = recordStart + span.offset
            file.bytes.copyOfRange(from, from + span.length).copyInto(bytes, cursor)
            cursor += span.length
        }
        return bytes
    }

    /* 标注句序列:以 0x00 结尾的非空字节串,零填充自然被跳过 */
    private fun sentences(bytes: ByteArray): List<ByteArray> {
        val sentences = ArrayList<ByteArray>()
        var start = -1
        for (index in bytes.indices) {
            if (bytes[index] == SENTENCE_END) {
                if (start >= 0) {
                    sentences += bytes.copyOfRange(start, index)
                }
                start = -1
            } else if (start < 0) {
                start = index
            }
        }
        if (start >= 0) {
            sentences += bytes.copyOfRange(start, bytes.size)
        }
        return sentences
    }

    /* 单句:+起始 [0x15 时长] 0x14 文本 0x14 */
    private fun annotation(sentence: ByteArray): EdfAnnotationBo {
        val mark = sentence.indexOfFirst { it == MARK }
        if (mark < 0) {
            throw EdfReadException("EDF+ 标注格式错误: 缺少标注分隔符")
        }
        val number = sentence.copyOfRange(0, mark)
        val durationMark = number.indexOfFirst { it == DURATION_MARK }
        val onset = if (durationMark < 0) number else number.copyOfRange(0, durationMark)
        val duration = if (durationMark < 0) null else number.copyOfRange(durationMark + 1, number.size)
        val body = sentence.copyOfRange(mark + 1, sentence.size)
        return EdfAnnotationBo(seconds(onset, "起始"), duration?.let { seconds(it, "时长") }, text(body))
    }

    /* TAL 数字(秒):非负数带正号前缀;NaN 与无穷不合式 */
    private fun seconds(bytes: ByteArray, label: String): Double {
        val value = bytes.toString(Charsets.UTF_8).trim().removePrefix("+").toDoubleOrNull()
        if (value == null || !value.isFinite()) {
            throw EdfReadException("EDF+ 标注格式错误: $label 不是数字")
        }
        return value
    }

    /* 标注文本:至下一个分隔符为止 */
    private fun text(bytes: ByteArray): String {
        val end = bytes.indexOfFirst { it == MARK }
        return (if (end < 0) bytes else bytes.copyOfRange(0, end)).toString(Charsets.UTF_8)
    }

    private companion object {
        const val SENTENCE_END: Byte = 0
        const val MARK: Byte = 20
        const val DURATION_MARK: Byte = 21
    }
}
