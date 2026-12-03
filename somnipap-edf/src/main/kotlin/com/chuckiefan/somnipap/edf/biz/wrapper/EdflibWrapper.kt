package com.chuckiefan.somnipap.edf.biz.wrapper

import com.chuckiefan.somnipap.edf.api.model.EdfAnnotation
import com.chuckiefan.somnipap.edf.api.model.EdfFileType
import com.chuckiefan.somnipap.edf.api.model.EdfHeader
import com.chuckiefan.somnipap.edf.api.model.EdfSignal
import com.chuckiefan.somnipap.edf.api.model.EdfStartDateTime
import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException
import com.teuniz.edflib.EDFreader
import java.io.IOException
import java.nio.file.Path

/**
 * com.teuniz.edflib.EDFreader 的封装类。负责打开文件,把库返回的头部、信号与标注
 * 装配为本模块的不可变模型,并提供样本定位与顺序读取;第三方类型不出本类,
 * 库异常在此统一翻译成 [EdfReadException]。
 */
internal class EdflibWrapper private constructor(
    private val reader: EDFreader,
    val header: EdfHeader,
    val signals: List<EdfSignal>,
    val annotations: List<EdfAnnotation>,
) : AutoCloseable {
    /** 定位到信号的指定样本处;底层读取按当前游标顺序进行 */
    fun seek(
        signalIndex: Int,
        sampleOffset: Long,
    ) {
        try {
            reader.fseek(signalIndex, sampleOffset, EDFreader.EDFSEEK_SET)
        } catch (e: Exception) {
            throw EdfReadException("样本定位失败(信号 $signalIndex,偏移 $sampleOffset): ${e.message}", e)
        }
    }

    /** 从当前游标顺序读取 count 个样本(物理值) */
    fun readPhysicalSamples(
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
            throw EdfReadException("样本读取失败(信号 $signalIndex,数量 $count): ${e.message}", e)
        }
    }

    override fun close() {
        try {
            reader.close()
        } catch (e: IOException) {
            throw EdfReadException("EDF 文件关闭失败: ${e.message}", e)
        }
    }

    companion object {
        /** 打开 EDF/EDF+ 文件并一次性装配头部、信号与标注;文件不存在或格式错误时抛出 [EdfReadException] */
        fun open(path: Path): EdflibWrapper {
            val lib =
                try {
                    EDFreader(path.toString())
                } catch (e: Exception) {
                    throw EdfReadException("EDF 文件打开失败: $path: ${e.message}", e)
                }
            try {
                return EdflibWrapper(lib, buildHeader(lib), buildSignals(lib), buildAnnotations(lib))
            } catch (e: Exception) {
                runCatching { lib.close() }
                throw EdfReadException("EDF 文件信息装配失败: $path: ${e.message}", e)
            }
        }

        private fun buildHeader(lib: EDFreader): EdfHeader = EdfHeader(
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

        private fun buildSignals(lib: EDFreader): List<EdfSignal> = (0 until lib.numSignals).map { i ->
            /* 标签是上层信号映射的关键字,子头里的尾部填充空格在此归一 */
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

        private fun buildAnnotations(lib: EDFreader): List<EdfAnnotation> = lib.annotationslist.map { a ->
            val durationSeconds =
                if (a.duration < 0) {
                    null
                } else {
                    a.duration / EDFreader.EDFLIB_TIME_DIMENSION.toDouble()
                }
            EdfAnnotation(
                onsetSeconds = a.onset / EDFreader.EDFLIB_TIME_DIMENSION.toDouble(),
                durationSeconds = durationSeconds,
                text = a.description ?: "",
            )
        }

        private fun fileType(lib: EDFreader): EdfFileType = when (lib.fileType) {
            EDFreader.EDFLIB_FILETYPE_EDF -> EdfFileType.EDF
            EDFreader.EDFLIB_FILETYPE_EDFPLUS -> EdfFileType.EDF_PLUS
            EDFreader.EDFLIB_FILETYPE_BDF -> EdfFileType.BDF
            EDFreader.EDFLIB_FILETYPE_BDFPLUS -> EdfFileType.BDF_PLUS
            else -> error("未知的 EDF 文件类型: ${lib.fileType}")
        }
    }
}
