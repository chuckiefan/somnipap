package com.chuckiefan.somnipap.edf.testing

import java.io.FileOutputStream
import java.nio.charset.Charset
import java.nio.file.Path
import java.time.LocalDateTime
import java.util.Locale

/** 数据信号定义 */
data class FixtureSignal(
    val label: String,
    /** 标签字段的写出编码,默认 US_ASCII;非 ASCII 标签约束测试用 UTF-8 或 GBK 落盘高位字节 */
    val labelCharset: Charset = Charsets.US_ASCII,
    val unit: String = "u",
    /** 单位字段的写出编码,默认 US_ASCII;UTF-8 单位测试用它落盘高位字节 */
    val unitCharset: Charset = Charsets.US_ASCII,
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
    /** 与 [FixtureSpec.signals] 的顺序一一对应,长度须等于各自 samplesPerRecord */
    val samples: List<ShortArray>,
    val annotations: List<FixtureAnnotation> = emptyList(),
)

/** 一次 EDF 写出的完整定义,由 [EdfFixtureWriter.write] 消费 */
data class FixtureSpec(
    val path: Path,
    val patient: String,
    val recording: String,
    /** 传 "EDF+C" 生成 EDF+(自动追加标注通道),传 null 生成普通 EDF */
    val reserved: String?,
    val start: LocalDateTime,
    val recordDurationSeconds: Long,
    val signals: List<FixtureSignal>,
    val records: List<FixtureRecord>,
    /** EDF+ 标注通道放在数据信号之前(真实 S10 的 EVE/CSL 形态);默认追加在数据信号之后 */
    val annotationFirst: Boolean = false,
    /** 只写文件头:记录数字段写 -1,不写数据记录(真实 S10 的零记录文件) */
    val headerOnly: Boolean = false,
) {
    /** 是否按 EDF+ 写出 */
    val plus: Boolean
        get() = reserved != null && reserved.startsWith("EDF+")
}

/** 文件布局:由标注内容与信号清单推导的尺寸信息 */
private data class FixtureLayout(
    /** 每条数据记录的标注通道内容(TAL 字节序列),普通 EDF 为空 */
    val annotationTals: List<List<Byte>>,
    /** 标注通道每记录采样数(字节按 16 位对齐后的半数),普通 EDF 为 0 */
    val annotationSamplesPerRecord: Int,
    /** 主头声明的信号总数(含 EDF+ 标注通道) */
    val totalSignals: Int,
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
    private const val CTRL_MARK: Byte = 20
    private const val CTRL_DURATION: Byte = 21
    private const val TAL_END: Byte = 0

    /**
     * 写出 EDF 文件。spec.reserved 传 "EDF+C" 即生成 EDF+(自动追加标注通道),
     * 传 null 生成普通 EDF(忽略各记录的标注)。
     */
    fun write(spec: FixtureSpec) {
        validate(spec)
        val layout = layoutOf(spec)
        FileOutputStream(spec.path.toFile()).use { out ->
            writeHeader(out, spec, layout)
            writeSignalSubheaders(out, spec, layout)
            writeDataRecords(out, spec, layout)
        }
    }

    /* 校验定义与样本形状的一致性;EDF+ 允许无数据信号的纯标注文件 */
    private fun validate(spec: FixtureSpec) {
        require(spec.signals.isNotEmpty() || spec.plus) { "数据信号与标注通道不可同时为空" }
        require(spec.records.isNotEmpty() || spec.headerOnly) { "至少要有一条数据记录,或显式声明只写文件头" }
        spec.records.forEachIndexed { r, record ->
            require(record.samples.size == spec.signals.size) {
                "记录 $r 的样本数组数 ${record.samples.size} 与信号数 ${spec.signals.size} 不一致"
            }
            spec.signals.forEachIndexed { s, signal ->
                require(record.samples[s].size == signal.samplesPerRecord) {
                    "记录 $r 信号 $s(${signal.label})的样本数 ${record.samples[s].size} 与定义 ${signal.samplesPerRecord} 不一致"
                }
            }
            if (!spec.plus) {
                require(record.annotations.isEmpty()) { "普通 EDF 不携带标注,记录 $r 传入了标注" }
            }
        }
    }

    /* 按标注内容与信号清单推导布局:普通 EDF 只有数据信号,EDF+ 追加标注通道 */
    private fun layoutOf(spec: FixtureSpec): FixtureLayout {
        if (!spec.plus) {
            return FixtureLayout(emptyList(), 0, spec.signals.size)
        }
        val tals = spec.records.mapIndexed { r, record -> recordTals(r, record, spec.recordDurationSeconds) }
        val bytesPerRecord = ((tals.maxOfOrNull { it.size } ?: 0) + 1) / 2 * 2
        return FixtureLayout(
            annotationTals = tals,
            annotationSamplesPerRecord = bytesPerRecord / 2,
            totalSignals = spec.signals.size + 1,
        )
    }

    /* 主头 256 字节;头部大小按"主头 1 + 每信号 256 字节"计算 */
    private fun writeHeader(out: FileOutputStream, spec: FixtureSpec, layout: FixtureLayout) {
        out.write(text("0", 8))
        out.write(text(spec.patient, 80))
        out.write(text(spec.recording, 80))
        out.write(
            text(
                "%02d.%02d.%02d".format(Locale.ROOT, spec.start.dayOfMonth, spec.start.monthValue, spec.start.year % 100),
                8,
            ),
        )
        out.write(text("%02d.%02d.%02d".format(Locale.ROOT, spec.start.hour, spec.start.minute, spec.start.second), 8))
        out.write(number((1 + layout.totalSignals) * 256L, 8))
        out.write(text(spec.reserved ?: "", 44))
        out.write(number(if (spec.headerOnly) -1L else spec.records.size.toLong(), 8))
        out.write(number(spec.recordDurationSeconds, 8))
        out.write(number(layout.totalSignals.toLong(), 4))
    }

    /*
     * 信号子头区按字段优先存放:先写所有信号的同一字段,再写下一字段;
     * EDF+ 在数据信号之后追加标注通道(换能器与预滤波字段必须全空格,
     * 量程为 16 位数字全幅)。
     */
    private fun writeSignalSubheaders(out: FileOutputStream, spec: FixtureSpec, layout: FixtureLayout) {
        val channels = allChannels(spec, layout)
        writeHeadSubheaderFields(out, channels)
        writeTailSubheaderFields(out, channels)
    }

    /* 子头前段字段:标签/换能器/单位/物理量程,先写所有信号的同一字段再写下一字段 */
    private fun writeHeadSubheaderFields(out: FileOutputStream, channels: List<FixtureSignal>) {
        channels.forEach { out.write(text(it.label, 16, it.labelCharset)) }
        channels.forEach { out.write(text(it.transducer, 80)) }
        channels.forEach { out.write(text(it.unit, 8, it.unitCharset)) }
        channels.forEach { out.write(number(it.physicalMinimum, 8)) }
        channels.forEach { out.write(number(it.physicalMaximum, 8)) }
    }

    /* 子头后段字段:数字量程/预滤波/采样数/保留 */
    private fun writeTailSubheaderFields(out: FileOutputStream, channels: List<FixtureSignal>) {
        channels.forEach { out.write(number(it.digitalMinimum.toLong(), 8)) }
        channels.forEach { out.write(number(it.digitalMaximum.toLong(), 8)) }
        channels.forEach { out.write(text(it.preFiltering, 80)) }
        channels.forEach { out.write(number(it.samplesPerRecord.toLong(), 8)) }
        channels.forEach { out.write(text("", 32)) }
    }

    /* 子头写出的通道清单:数据信号;EDF+ 按选项把标注通道放在最前或最后 */
    private fun allChannels(spec: FixtureSpec, layout: FixtureLayout): List<FixtureSignal> = when {
        !spec.plus -> spec.signals
        spec.annotationFirst -> listOf(annotationChannel(layout.annotationSamplesPerRecord)) + spec.signals
        else -> spec.signals + annotationChannel(layout.annotationSamplesPerRecord)
    }

    /* EDF+ 标注通道的子头定义 */
    private fun annotationChannel(samplesPerRecord: Int): FixtureSignal = FixtureSignal(
        label = ANNOTATION_LABEL,
        unit = "",
        samplesPerRecord = samplesPerRecord,
        physicalMinimum = -32768.0,
        physicalMaximum = 32767.0,
        digitalMinimum = -32768,
        digitalMaximum = 32767,
    )

    /* 数据记录区:每条记录内按信号顺序交错;标注通道按选项在最前或最后,内容为 TAL 字节加 0x00 填充 */
    private fun writeDataRecords(out: FileOutputStream, spec: FixtureSpec, layout: FixtureLayout) {
        spec.records.forEachIndexed { r, record ->
            if (spec.plus && spec.annotationFirst) {
                out.write(annotationBlock(layout, r))
            }
            record.samples.forEach { samples ->
                samples.forEach { out.writeLeShort(it.toInt()) }
            }
            if (spec.plus && !spec.annotationFirst) {
                out.write(annotationBlock(layout, r))
            }
        }
    }

    /* 单条记录的标注通道内容:TAL 字节加 0x00 填充到通道宽度 */
    private fun annotationBlock(layout: FixtureLayout, recordIndex: Int): ByteArray {
        val tals = layout.annotationTals[recordIndex].toByteArray()
        return tals + ByteArray(layout.annotationSamplesPerRecord * 2 - tals.size)
    }

    /* 每条记录的标注通道内容:时间基准标注 + 本记录携带的标注,按 TAL 语法串接 */
    private fun recordTals(recordIndex: Int, record: FixtureRecord, recordDurationSeconds: Long): List<Byte> {
        val bytes = ArrayList<Byte>()
        bytes += tal(recordIndex * recordDurationSeconds.toDouble(), null, "")
        record.annotations.forEach { bytes += tal(it.onsetSeconds, it.durationSeconds, it.text) }
        return bytes
    }

    /**
     * 组装单个标注的 TAL 字节序列。底层库要求:时长控制字节(0x15)必须紧跟
     * 起始时刻数字(由它闭合起始字段),时长字段再以 0x15 闭合;无时长时
     * 起始字段由 0x15 闭合。即:+起始 [21 时长] 20 文本 20 00。
     */
    private fun tal(onsetSeconds: Double, durationSeconds: Double?, text: String): List<Byte> {
        val bytes = ArrayList<Byte>()
        /* EDF+ 规定起始时刻带符号前缀(非负加正号,负数自带负号),时长则不带 */
        val sign = if (onsetSeconds >= 0) "+" else ""
        bytes += (sign + edfNumber(onsetSeconds)).toByteArray(Charsets.US_ASCII).toList()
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

    /** EDF 数字的文本形式:整数直接写,小数带 8 位小数(Locale.ROOT,防逗号小数点环境产出非法字段) */
    private fun edfNumber(value: Double): String = if (value == Math.floor(value) && !value.isInfinite()) {
        value.toLong().toString()
    } else {
        "%.8f".format(Locale.ROOT, value)
    }

    /** 文本字段:左对齐,空格补位,超长报错;编码默认 US_ASCII */
    private fun text(value: String, width: Int, charset: Charset = Charsets.US_ASCII): ByteArray {
        val bytes = value.toByteArray(charset)
        require(bytes.size <= width) { "字段超长:$value 超过 $width 字节" }
        return bytes + ByteArray(width - bytes.size) { ' '.code.toByte() }
    }

    /** 16 位小端整数写出 */
    private fun FileOutputStream.writeLeShort(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
    }

    /** 数字字段:左对齐(数字在前,空格补位) */
    private fun number(value: Long, width: Int): ByteArray = text(value.toString(), width)

    private fun number(value: Double, width: Int): ByteArray = text(
        if (value == Math.floor(value)) {
            value.toLong().toString()
        } else {
            "%.8f".format(Locale.ROOT, value)
        },
        width,
    )

    private fun number(value: Int, width: Int): ByteArray = text(value.toString(), width)
}
