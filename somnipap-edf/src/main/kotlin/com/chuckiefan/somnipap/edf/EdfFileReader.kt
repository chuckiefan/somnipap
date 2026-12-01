package com.chuckiefan.somnipap.edf

import com.teuniz.edflib.EDFException
import com.teuniz.edflib.EDFreader
import java.io.IOException
import java.nio.file.Path

/**
 * EDF/EDF+ 文件只读门面。封装第三方库 com.teuniz.edflib.EDFreader,
 * 对外只暴露本模块的不可变数据对象,第三方类型不进入 API,便于日后替换底层实现。
 *
 * [signals] 只含数据信号(与样本读取的信号序号一一对应);EDF+ 标注通道
 * 不进入信号清单,标注统一经 [annotations] 读取。头部、信号与标注在打开时
 * 一次性装配完成;样本读取每次显式定位后顺序读取,多信号交错读取、
 * 同一记录重复读取互不干扰。
 */
class EdfFileReader private constructor(
    private val reader: EDFreader,
    val header: EdfHeader,
    val signals: List<EdfSignal>,
    val annotations: List<EdfAnnotation>,
) : AutoCloseable {
    private var closed = false

    /** 读取数据信号的整条记录样本(物理值),长度等于该信号的单记录采样数 */
    fun readRecord(
        signalIndex: Int,
        recordIndex: Long,
    ): DoubleArray {
        check(!closed) { "reader 已关闭" }
        val signal = signal(signalIndex)
        require(recordIndex in 0 until header.recordCount) {
            "recordIndex 越界: $recordIndex,有效范围 [0, ${header.recordCount})"
        }
        seek(signalIndex, recordIndex * signal.samplesPerRecord.toLong())
        return readForward(signalIndex, signal.samplesPerRecord)
    }

    /** 读取数据信号从 offset 起 count 个样本(物理值) */
    fun readSamples(
        signalIndex: Int,
        offset: Long,
        count: Int,
    ): DoubleArray {
        check(!closed) { "reader 已关闭" }
        val signal = signal(signalIndex)
        require(count >= 0) { "count 不能为负: $count" }
        if (count == 0) {
            return DoubleArray(0)
        }
        require(offset in 0 until signal.totalSamples) {
            "offset 越界: $offset,有效范围 [0, ${signal.totalSamples})"
        }
        require(offset + count <= signal.totalSamples) {
            "读取区间 [$offset, ${offset + count}) 超出信号总采样数 ${signal.totalSamples}"
        }
        seek(signalIndex, offset)
        return readForward(signalIndex, count)
    }

    /**
     * 数据信号全部样本的惰性序列(逐记录读取,物理值)。
     * 每次消费序列都独立重新读取,可多次消费。
     */
    fun samples(signalIndex: Int): Sequence<Double> =
        sequence {
            check(!closed) { "reader 已关闭" }
            val signal = signal(signalIndex)
            for (recordIndex in 0 until header.recordCount) {
                seek(signalIndex, recordIndex * signal.samplesPerRecord.toLong())
                yieldAll(readForward(signalIndex, signal.samplesPerRecord).asIterable())
            }
        }

    override fun close() {
        if (closed) {
            return
        }
        closed = true
        try {
            reader.close()
        } catch (e: IOException) {
            throw EdfReadException("EDF 文件关闭失败: ${e.message}", e)
        }
    }

    private fun signal(signalIndex: Int): EdfSignal {
        require(signalIndex in signals.indices) {
            "signalIndex 越界: $signalIndex,有效范围 [0, ${signals.size})"
        }
        return signals[signalIndex]
    }

    /** 定位到信号的指定样本处;底层读取按当前游标顺序进行 */
    private fun seek(
        signalIndex: Int,
        sampleOffset: Long,
    ) {
        try {
            reader.fseek(signalIndex, sampleOffset, EDFreader.EDFSEEK_SET)
        } catch (e: Exception) {
            throw wrapRead(e, "样本定位失败(信号 $signalIndex,偏移 $sampleOffset)")
        }
    }

    /** 从当前游标顺序读取 count 个样本 */
    private fun readForward(
        signalIndex: Int,
        count: Int,
    ): DoubleArray {
        val buffer = DoubleArray(count)
        try {
            val read = reader.readPhysicalSamples(signalIndex, buffer)
            require(read == count) {
                "样本读取不足:期望 $count,实际 $read(信号 $signalIndex)"
            }
            return buffer
        } catch (e: Exception) {
            throw wrapRead(e, "样本读取失败(信号 $signalIndex,数量 $count)")
        }
    }

    private fun wrapRead(
        e: Exception,
        context: String,
    ): EdfReadException = EdfReadException("$context: ${e.message}", e)

    companion object {
        /** 打开 EDF/EDF+ 文件;文件不存在或格式错误时抛出 [EdfReadException] */
        fun open(path: Path): EdfFileReader {
            val lib =
                try {
                    EDFreader(path.toString())
                } catch (e: EDFException) {
                    throw EdfReadException("EDF 文件打开失败: $path: ${e.message}", e)
                } catch (e: IOException) {
                    throw EdfReadException("EDF 文件打开失败: $path: ${e.message}", e)
                }
            try {
                return EdfFileReader(lib, buildHeader(lib), buildSignals(lib), buildAnnotations(lib))
            } catch (e: Exception) {
                runCatching { lib.close() }
                throw if (e is EdfReadException) e else EdfReadException("EDF 文件信息装配失败: $path: ${e.message}", e)
            }
        }

        private fun buildHeader(lib: EDFreader): EdfHeader =
            EdfHeader(
                fileType = fileType(lib),
                patient = lib.patient.trim(),
                recording = lib.recording.trim(),
                patientCode = lib.patientCode.trim(),
                gender = lib.patientGender.trim(),
                birthDate = lib.patientBirthDate.trim(),
                patientName = lib.patientName.trim(),
                patientAdditional = lib.patientAdditional.trim(),
                administrationCode = lib.administrationCode.trim(),
                technician = lib.technician.trim(),
                equipment = lib.equipment.trim(),
                recordingAdditional = lib.recordingAdditional.trim(),
                startAt =
                    EdfStartDateTime(
                        year = lib.startDateYear,
                        month = lib.startDateMonth,
                        day = lib.startDateDay,
                        hour = lib.startTimeHour,
                        minute = lib.startTimeMinute,
                        second = lib.startTimeSecond,
                        millisecond = (lib.startTimeSubSecond / 10_000L).toInt(),
                    ),
                reserved = lib.reserved.trim(),
                recordCount = lib.numDataRecords,
                recordDurationSeconds = lib.longDataRecordDuration / EDFreader.EDFLIB_TIME_DIMENSION.toDouble(),
                signalCount = lib.numSignals,
            )

        private fun buildSignals(lib: EDFreader): List<EdfSignal> =
            (0 until lib.numSignals).map { i ->
                // 标签是上层信号映射的关键字,子头里的尾部填充空格在此归一
                EdfSignal(
                    index = i,
                    label = lib.getSignalLabel(i).trim(),
                    transducer = lib.getTransducer(i).trim(),
                    physicalUnit = lib.getPhysicalDimension(i).trim(),
                    physicalMinimum = lib.getPhysicalMinimum(i),
                    physicalMaximum = lib.getPhysicalMaximum(i),
                    digitalMinimum = lib.getDigitalMinimum(i),
                    digitalMaximum = lib.getDigitalMaximum(i),
                    preFiltering = lib.getPreFilter(i).trim(),
                    samplesPerRecord = lib.getSampelsPerDataRecord(i),
                    totalSamples = lib.getTotalSamples(i),
                    sampleRateHz = lib.getSampleFrequency(i),
                    reserved = lib.getReserved(i).trim(),
                )
            }

        private fun buildAnnotations(lib: EDFreader): List<EdfAnnotation> =
            lib.annotationslist.map { a ->
                EdfAnnotation(
                    onsetSeconds = a.onset / EDFreader.EDFLIB_TIME_DIMENSION.toDouble(),
                    durationSeconds = if (a.duration < 0) null else a.duration / EDFreader.EDFLIB_TIME_DIMENSION.toDouble(),
                    text = a.description ?: "",
                )
            }

        private fun fileType(lib: EDFreader): EdfFileType =
            when (lib.fileType) {
                EDFreader.EDFLIB_FILETYPE_EDF -> EdfFileType.EDF
                EDFreader.EDFLIB_FILETYPE_EDFPLUS -> EdfFileType.EDF_PLUS
                EDFreader.EDFLIB_FILETYPE_BDF -> EdfFileType.BDF
                EDFreader.EDFLIB_FILETYPE_BDFPLUS -> EdfFileType.BDF_PLUS
                else -> throw EdfReadException("未知的 EDF 文件类型: ${lib.fileType}")
            }
    }
}
