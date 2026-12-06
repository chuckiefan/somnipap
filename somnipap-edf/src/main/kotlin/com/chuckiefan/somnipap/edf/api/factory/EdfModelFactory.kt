package com.chuckiefan.somnipap.edf.api.factory

import com.chuckiefan.somnipap.edf.api.model.EdfAnnotation
import com.chuckiefan.somnipap.edf.api.model.EdfFileType
import com.chuckiefan.somnipap.edf.api.model.EdfHeader
import com.chuckiefan.somnipap.edf.api.model.EdfSignal
import com.chuckiefan.somnipap.edf.api.model.EdfStartDateTime
import com.chuckiefan.somnipap.edf.biz.EdfPlusFields
import com.chuckiefan.somnipap.edf.biz.bo.EdfParsedFileBo

/** EDF 模型装配工厂:把 biz 层的解析结果转成对外的不可变模型(api 层发起调用时的 bean 转换)。 */
class EdfModelFactory {
    /** 主头模型:EDF+ 文件按规范拆出患者与录制的子字段,原始字段置空 */
    fun header(parsed: EdfParsedFileBo): EdfHeader {
        val main = parsed.file.main
        val patient = if (main.plus) EdfPlusFields.patient(main.patient) else EMPTY_PATIENT
        val recording = if (main.plus) EdfPlusFields.recording(main.recording) else null
        val start = main.start
        return EdfHeader(
            fileType = if (main.plus) EdfFileType.EDF_PLUS else EdfFileType.EDF,
            patient = if (main.plus) "" else main.patient,
            recording = if (recording == null) main.recording else "",
            patientCode = patient.code,
            gender = patient.sex,
            birthDate = patient.birthDate,
            patientName = patient.name,
            patientAdditional = patient.additional,
            administrationCode = recording?.administrationCode ?: "",
            technician = recording?.technician ?: "",
            equipment = recording?.equipment ?: "",
            recordingAdditional = recording?.additional ?: "",
            startAt = EdfStartDateTime(start.year, start.month, start.day, start.hour, start.minute, start.second, 0),
            reserved = main.reserved,
            recordCount = main.recordCount,
            recordDurationSeconds = main.recordDurationSeconds,
            signalCount = parsed.file.dataSignals.size,
        )
    }

    /** 数据信号清单(标注通道不在其中),序号从 0 起重新编号 */
    fun signals(parsed: EdfParsedFileBo): List<EdfSignal> = parsed.file.dataSignals.mapIndexed { index, data ->
        val raw = data.subheader
        EdfSignal(
            index = index,
            label = raw.label,
            transducer = raw.transducer,
            physicalUnit = raw.physicalUnit,
            physicalMinimum = raw.physicalMinimum,
            physicalMaximum = raw.physicalMaximum,
            digitalMinimum = raw.digitalMinimum,
            digitalMaximum = raw.digitalMaximum,
            preFiltering = raw.preFiltering,
            samplesPerRecord = raw.samplesPerRecord,
            totalSamples = raw.samplesPerRecord.toLong() * parsed.file.main.recordCount,
            sampleRateHz = sampleRateHz(raw.samplesPerRecord, parsed.file.main.recordDurationSeconds),
            reserved = raw.reserved,
        )
    }

    /* 采样率:记录时长不大于 0 时为 0 */
    private fun sampleRateHz(samplesPerRecord: Int, recordDurationSeconds: Double): Double {
        if (recordDurationSeconds <= 0.0) {
            return 0.0
        }
        return samplesPerRecord / recordDurationSeconds
    }

    /** 标注清单 */
    fun annotations(parsed: EdfParsedFileBo): List<EdfAnnotation> =
        parsed.annotations.map { EdfAnnotation(it.onsetSeconds, it.durationSeconds, it.text) }

    private companion object {
        val EMPTY_PATIENT = EdfPlusFields.Patient("", "", "", "", "")
    }
}
