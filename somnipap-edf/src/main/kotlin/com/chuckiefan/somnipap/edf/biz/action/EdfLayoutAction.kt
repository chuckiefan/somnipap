package com.chuckiefan.somnipap.edf.biz.action

import com.chuckiefan.somnipap.edf.biz.bo.EdfDataSignalBo
import com.chuckiefan.somnipap.edf.biz.bo.EdfFileBo
import com.chuckiefan.somnipap.edf.biz.bo.EdfMainHeaderBo
import com.chuckiefan.somnipap.edf.biz.bo.EdfRawSignalBo
import com.chuckiefan.somnipap.edf.biz.bo.EdfSignalSpanBo
import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException

/**
 * EDF 记录布局:按信号在文件中的顺序排出各信号在单条数据记录内的字节区间,
 * 校验子头量程与数据区长度。EDF+ 文件必须含标注通道;有数据记录时单条记录必须占字节。
 */
class EdfLayoutAction {
    /** 装配文件本体;内容不合式时抛出 EdfReadException */
    fun build(bytes: ByteArray, main: EdfMainHeaderBo, rawSignals: List<EdfRawSignalBo>): EdfFileBo {
        rawSignals.forEach { validate(it) }
        val offsets = offsets(rawSignals)
        val recordSize = rawSignals.sumOf { it.samplesPerRecord * BYTES_PER_SAMPLE }
        val recordBytes = main.recordCount * recordSize
        requireRecordBytes(main, recordSize)
        if (bytes.size < main.headerSize + recordBytes) {
            throw EdfReadException("EDF 文件格式错误: 数据区截断,不足 $recordBytes 字节")
        }
        if (main.plus && rawSignals.none { it.isAnnotation }) {
            throw EdfReadException("EDF+ 文件缺少标注通道")
        }
        return EdfFileBo(
            bytes = bytes,
            main = main,
            dataSignals = rawSignals.filterNot { it.isAnnotation }.map { EdfDataSignalBo(it, offsets.getValue(it.fileIndex)) },
            annotationSignals =
            rawSignals.filter { it.isAnnotation }.map {
                EdfSignalSpanBo(offsets.getValue(it.fileIndex), it.samplesPerRecord * BYTES_PER_SAMPLE)
            },
            recordSize = recordSize,
        )
    }

    /* 各信号在单条数据记录内的字节偏移:按信号顺序累加 */
    private fun offsets(rawSignals: List<EdfRawSignalBo>): Map<Int, Int> {
        var offset = 0
        return rawSignals.associate { signal ->
            val start = offset
            offset += signal.samplesPerRecord * BYTES_PER_SAMPLE
            signal.fileIndex to start
        }
    }

    /* 记录字节:有数据记录时单条记录必须占字节;全部信号每记录采样数为 0 的记录不携带任何数据,文件不合式 */
    private fun requireRecordBytes(main: EdfMainHeaderBo, recordSize: Int) {
        if (main.recordCount > 0 && recordSize == 0) {
            throw EdfReadException("EDF 文件格式错误: 记录数为 ${main.recordCount},但单条数据记录没有字节")
        }
    }

    /* 子头合法性:数字量程上限须大于下限(换算的分母),单记录采样数不为负 */
    private fun validate(signal: EdfRawSignalBo) {
        if (signal.digitalMaximum <= signal.digitalMinimum || signal.samplesPerRecord < 0) {
            throw EdfReadException("EDF 文件格式错误: 信号 ${signal.fileIndex}(${signal.label})的量程或采样数不合式")
        }
    }

    private companion object {
        const val BYTES_PER_SAMPLE = 2
    }
}
