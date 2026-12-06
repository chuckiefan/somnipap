package com.chuckiefan.somnipap.edf.biz.action

import com.chuckiefan.somnipap.edf.biz.EdfFieldText
import com.chuckiefan.somnipap.edf.biz.bo.EdfRawSignalBo
import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException

/** 信号子头的一个字段组:单信号宽度(字节)与字段名 */
private data class SubheaderGroup(val width: Int, val label: String)

/**
 * EDF 信号子头区解析:每信号 256 字节,按字段优先排布(先写全部信号的标签,
 * 再写全部信号的换能器,依此类推)。取出全部信号的子头取值,含 EDF+ 标注通道。
 */
class EdfSignalHeaderParseAction {
    /** 解析 signalCount 个信号的子头;文件字节不足头部大小时抛出 EdfReadException */
    fun parse(bytes: ByteArray, signalCount: Int): List<EdfRawSignalBo> {
        val headerSize = (signalCount + 1) * HEADER_SIZE
        if (bytes.size < headerSize) {
            throw EdfReadException("EDF 文件格式错误: 文件头截断,不足 $headerSize 字节")
        }
        return (0 until signalCount).map { signal(bytes, signalCount, it) }
    }

    /* 单个信号的子头取值 */
    private fun signal(bytes: ByteArray, signalCount: Int, index: Int): EdfRawSignalBo {
        val fields = fields(bytes, signalCount, index)
        return EdfRawSignalBo(
            fileIndex = index,
            label = fields.getValue(LABEL),
            transducer = fields.getValue(TRANSDUCER),
            physicalUnit = fields.getValue(UNIT),
            physicalMinimum = number(fields, PHYSICAL_MINIMUM),
            physicalMaximum = number(fields, PHYSICAL_MAXIMUM),
            digitalMinimum = integer(fields, DIGITAL_MINIMUM),
            digitalMaximum = integer(fields, DIGITAL_MAXIMUM),
            preFiltering = fields.getValue(PRE_FILTER),
            samplesPerRecord = integer(fields, SAMPLES_PER_RECORD),
            reserved = fields.getValue(RESERVED),
        )
    }

    /* 信号 index 的全部子头字段原文:按字段组依次推进组起点,组内按信号序号取字段 */
    private fun fields(bytes: ByteArray, signalCount: Int, index: Int): Map<String, String> {
        var groupStart = HEADER_SIZE
        return GROUPS.associate { group ->
            val offset = groupStart + group.width * index
            val text = EdfFieldText.text(bytes, EdfFieldText.Field(offset, group.width, group.label))
            groupStart += group.width * signalCount
            group.label to text
        }
    }

    /* 字段小数;不是数字,或是 NaN、无穷这类非有限值时抛出 EdfReadException */
    private fun number(fields: Map<String, String>, label: String): Double {
        val text = fields.getValue(label)
        val value = text.toDoubleOrNull()
        if (value == null || !value.isFinite()) {
            throw EdfReadException("EDF 文件格式错误: 信号的$label 不是有限数字: '$text'")
        }
        return value
    }

    /* 字段整数;不是整数时抛出 EdfReadException */
    private fun integer(fields: Map<String, String>, label: String): Int = fields.getValue(label).toIntOrNull()
        ?: throw EdfReadException("EDF 文件格式错误: 信号的$label 不是整数: '${fields.getValue(label)}'")

    private companion object {
        const val HEADER_SIZE = 256
        const val LABEL = "标签"
        const val TRANSDUCER = "换能器"
        const val UNIT = "单位"
        const val PHYSICAL_MINIMUM = "物理量程下限"
        const val PHYSICAL_MAXIMUM = "物理量程上限"
        const val DIGITAL_MINIMUM = "数字量程下限"
        const val DIGITAL_MAXIMUM = "数字量程上限"
        const val PRE_FILTER = "预滤波"
        const val SAMPLES_PER_RECORD = "单记录采样数"
        const val RESERVED = "保留字段"

        /* 十个字段组,顺序即文件中的排布顺序 */
        val GROUPS =
            listOf(
                SubheaderGroup(16, LABEL),
                SubheaderGroup(80, TRANSDUCER),
                SubheaderGroup(8, UNIT),
                SubheaderGroup(8, PHYSICAL_MINIMUM),
                SubheaderGroup(8, PHYSICAL_MAXIMUM),
                SubheaderGroup(8, DIGITAL_MINIMUM),
                SubheaderGroup(8, DIGITAL_MAXIMUM),
                SubheaderGroup(80, PRE_FILTER),
                SubheaderGroup(8, SAMPLES_PER_RECORD),
                SubheaderGroup(32, RESERVED),
            )
    }
}
