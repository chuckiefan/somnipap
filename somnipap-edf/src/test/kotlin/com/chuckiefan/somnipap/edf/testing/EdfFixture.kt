package com.chuckiefan.somnipap.edf.testing

import java.io.FileOutputStream
import java.nio.file.Path
import java.time.LocalDateTime

/** 数据信号定义 */
data class FixtureSignal(
    val label: String,
    val unit: String = "u",
    val samplesPerRecord: Int,
    val physicalMinimum: Double = -2048.0,
    val physicalMaximum: Double = 2047.0,
    val digitalMinimum: Int = -2048,
    val digitalMaximum: Int = 2047,
    val transducer: String = "",
    val preFiltering: String = "",
)

/** 单条标注 */
data class FixtureAnnotation(
    /** 相对文件起点的秒数 */
    val onsetSeconds: Double,
    val durationSeconds: Double? = null,
    val text: String = "",
)

/** 一条数据记录:各数据信号的样本(数字值)+ 本记录携带的标注 */
data class FixtureRecord(
    /** 与 [EdfFixtureWriter.write] 的 signals 顺序一一对应,长度须等于各自 samplesPerRecord */
    val samples: List<ShortArray>,
    val annotations: List<FixtureAnnotation> = emptyList(),
)

/**
 * 按字节手工拼装 EDF/EDF+ 文件的测试夹具生成器,独立于任何第三方 EDF 库,
 * 使读取测试具备真正的独立校验意义。
 *
 * 格式事实:
 * - 主头 256 字节;信号子头区合计每信号 256 字节,但按字段优先存放
 *   (先写所有信号的标签,再写所有信号的换能器,依此类推);
 * - 数据为 16 位小端整数,按记录交错存放;
 * - 数字字段左对齐(数字在前、空格补位),文本字段左对齐空格补位;
 * - 起始日期为 "dd.mm.yy" 两位年份,起始时间为 "hh.mm.ss";
 * - EDF+ 以保留字段 "EDF+C" 开头,且信号尾部追加一条标注通道
 *   (标签固定 "EDF Annotations ",换能器与预滤波字段必须全空格),
 *   标注记录按 TAL 语法组织:每条记录先写时间基准标注(起始时刻为该记录
 *   的起点),再写各标注;单个标注为 `+起始 [21 时长] 20 文本 20 00`,
 *   起始时刻带正号前缀、时长不带(控制字节 0x15,记录以 0x00 结尾)。
 */
object EdfFixtureWriter {
    private const val ANNOTATION_LABEL = "EDF Annotations "
    private val CTRL_MARK: Byte = 20
    private val CTRL_DURATION: Byte = 21
    private val TAL_END: Byte = 0

    /**
     * 写出 EDF 文件。reserved 传 "EDF+C" 即生成 EDF+(自动追加标注通道),
     * 传 null 生成普通 EDF(忽略各记录的标注)。
     */
    fun write(
        path: Path,
        patient: String,
        recording: String,
        reserved: String?,
        start: LocalDateTime,
        recordDurationSeconds: Long,
        signals: List<FixtureSignal>,
        records: List<FixtureRecord>,
    ) {
        require(signals.isNotEmpty()) { "至少要有一个数据信号" }
        require(records.isNotEmpty()) { "至少要有一条数据记录" }
        val edfPlus = reserved != null && reserved.startsWith("EDF+")
        records.forEachIndexed { r, record ->
            require(record.samples.size == signals.size) {
                "记录 $r 的样本数组数 ${record.samples.size} 与信号数 ${signals.size} 不一致"
            }
            signals.forEachIndexed { s, signal ->
                require(record.samples[s].size == signal.samplesPerRecord) {
                    "记录 $r 信号 $s(${signal.label})的样本数 ${record.samples[s].size} 与定义 ${signal.samplesPerRecord} 不一致"
                }
            }
            if (!edfPlus) {
                require(record.annotations.isEmpty()) { "普通 EDF 不携带标注,记录 $r 传入了标注" }
            }
        }

        // 每条记录的标注通道内容:时间基准标注 + 本记录携带的标注,按 TAL 语法串接
        val annotationTals =
            records.mapIndexed { recordIndex, record ->
                val bytes = ArrayList<Byte>()
                bytes += tal(recordIndex * recordDurationSeconds.toDouble(), null, "")
                record.annotations.forEach { bytes += tal(it.onsetSeconds, it.durationSeconds, it.text) }
                bytes.toByteArray()
            }
        // 标注通道单记录字节数 = 全文件最长 TAL 序列向上取整到偶数(16 位样本的整数倍)
        val annotationBytesPerRecord = if (edfPlus) (annotationTals.maxOf { it.size } + 1) / 2 * 2 else 0
        val annotationSamplesPerRecord = annotationBytesPerRecord / 2
        val totalSignals = signals.size + if (edfPlus) 1 else 0
        val headerSize = 256 * (1 + totalSignals)

        FileOutputStream(path.toFile()).use { out ->
            // 主头
            out.write(text("0", 8))
            out.write(text(patient, 80))
            out.write(text(recording, 80))
            out.write(text("%02d.%02d.%02d".format(start.dayOfMonth, start.monthValue, start.year % 100), 8))
            out.write(text("%02d.%02d.%02d".format(start.hour, start.minute, start.second), 8))
            out.write(number(headerSize.toLong(), 8))
            out.write(text(reserved ?: "", 44))
            out.write(number(records.size.toLong(), 8))
            out.write(number(recordDurationSeconds, 8))
            out.write(number(totalSignals.toLong(), 4))

            // 信号子头:EDF 按字段优先存放——先写所有信号的同一字段,再写下一字段;
            // 各字段宽度 16/80/8/8/8/8/8/80/8/32,合计每信号 256 字节
            signals.forEach { out.write(text(it.label, 16)) }
            if (edfPlus) out.write(text(ANNOTATION_LABEL, 16))

            signals.forEach { out.write(text(it.transducer, 80)) }
            // EDF+ 规定标注通道的换能器与预滤波字段必须是全空格,否则底层库判为格式错误
            if (edfPlus) out.write(text("", 80))

            signals.forEach { out.write(text(it.unit, 8)) }
            if (edfPlus) out.write(text("", 8))

            signals.forEach { out.write(number(it.physicalMinimum, 8)) }
            if (edfPlus) out.write(number(-32768.0, 8))

            signals.forEach { out.write(number(it.physicalMaximum, 8)) }
            if (edfPlus) out.write(number(32767.0, 8))

            signals.forEach { out.write(number(it.digitalMinimum.toLong(), 8)) }
            if (edfPlus) out.write(number(-32768L, 8))

            signals.forEach { out.write(number(it.digitalMaximum.toLong(), 8)) }
            if (edfPlus) out.write(number(32767L, 8))

            signals.forEach { out.write(text(it.preFiltering, 80)) }
            if (edfPlus) out.write(text("", 80))

            signals.forEach { out.write(number(it.samplesPerRecord.toLong(), 8)) }
            if (edfPlus) out.write(number(annotationSamplesPerRecord.toLong(), 8))

            signals.forEach { out.write(text("", 32)) }
            if (edfPlus) out.write(text("", 32))

            // 数据记录:每条记录内按信号顺序交错
            records.forEachIndexed { r, record ->
                record.samples.forEach { samples ->
                    samples.forEach { out.writeLeShort(it.toInt()) }
                }
                if (edfPlus) {
                    out.write(annotationTals[r])
                    repeat(annotationBytesPerRecord - annotationTals[r].size) { out.write(0) }
                }
            }
        }
    }

    /**
     * 组装单个标注的 TAL 字节序列。底层库要求:时长控制字节(0x15)必须紧跟
     * 起始时刻数字(由它闭合起始字段),时长字段再以 0x15 闭合;无时长时
     * 起始字段由 0x15 闭合。即:+起始 [21 时长] 20 文本 20 00。
     */
    private fun tal(
        onsetSeconds: Double,
        durationSeconds: Double?,
        text: String,
    ): List<Byte> {
        val bytes = ArrayList<Byte>()
        // EDF+ 规定起始时刻必须带正号前缀,时长则不带
        bytes += ("+" + edfNumber(onsetSeconds)).toByteArray(Charsets.US_ASCII).toList()
        if (durationSeconds != null) {
            bytes += CTRL_DURATION
            bytes += edfNumber(durationSeconds).toByteArray(Charsets.US_ASCII).toList()
            bytes += CTRL_MARK
        } else {
            bytes += CTRL_MARK
        }
        bytes += text.toByteArray(Charsets.US_ASCII).toList()
        bytes += CTRL_MARK
        bytes += TAL_END
        return bytes
    }

    /** EDF 数字的文本形式:整数直接写,小数带 8 位小数 */
    private fun edfNumber(value: Double): String =
        if (value == Math.floor(value) && !value.isInfinite()) {
            "${value.toLong()}.00000000"
        } else {
            "%.8f".format(value)
        }

    /** 文本字段:左对齐,空格补位,超长报错 */
    private fun text(
        value: String,
        width: Int,
    ): ByteArray {
        val bytes = value.toByteArray(Charsets.US_ASCII)
        require(bytes.size <= width) { "字段超长:$value 超过 $width 字节" }
        return bytes + ByteArray(width - bytes.size) { ' '.code.toByte() }
    }

    /** 16 位小端整数写出 */
    private fun FileOutputStream.writeLeShort(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
    }

    /** 数字字段:左对齐(数字在前,空格补位)——EDFlib 的校验器只接受这种形式 */
    private fun number(
        value: Long,
        width: Int,
    ): ByteArray = text(value.toString(), width)

    private fun number(
        value: Double,
        width: Int,
    ): ByteArray = text(if (value == Math.floor(value)) value.toLong().toString() else value.toString(), width)

    private fun number(
        value: Int,
        width: Int,
    ): ByteArray = text(value.toString(), width)
}
