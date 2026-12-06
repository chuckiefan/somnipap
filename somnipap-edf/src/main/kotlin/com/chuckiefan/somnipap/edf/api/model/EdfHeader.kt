package com.chuckiefan.somnipap.edf.api.model

/**
 * EDF/EDF+ 文件主头(256 字节)解析结果。
 *
 * patient/recording 是文件头里的原始字段;EDF+ 文件按规范把这两个字段拆分为
 * 子字段(patientCode、gender 等),此时原始字段为空串、子字段有值;
 * 普通 EDF 则相反,只有原始字段有值。
 */
data class EdfHeader(
    val fileType: EdfFileType,
    /** 患者字段原文(EDF+ 中为空串) */
    val patient: String,
    /** 录制字段原文,ResMed 文件的设备序列号内嵌在此(EDF+ 中为空串) */
    val recording: String,
    /** EDF+ 患者编号子字段 */
    val patientCode: String,
    /** EDF+ 性别子字段,按原文返回(如 M、F 或占位 X),未标注时为空串 */
    val gender: String,
    /** EDF+ 出生日期子字段 */
    val birthDate: String,
    /** EDF+ 患者姓名子字段 */
    val patientName: String,
    /** EDF+ 患者附加信息子字段 */
    val patientAdditional: String,
    /** EDF+ 医院管理码子字段 */
    val administrationCode: String,
    /** EDF+ 技师子字段 */
    val technician: String,
    /** EDF+ 设备子字段 */
    val equipment: String,
    /** EDF+ 录制附加信息子字段 */
    val recordingAdditional: String,
    val startAt: EdfStartDateTime,
    /** 主头保留字段(EDF+ 以 "EDF+C"/"EDF+D" 开头) */
    val reserved: String,
    /** 数据记录条数 */
    val recordCount: Long,
    /** 单条数据记录时长(秒,可为小数) */
    val recordDurationSeconds: Double,
    /** 数据信号总数(EDF+ 标注通道不在此列,标注经 annotations 读取) */
    val signalCount: Int,
) {
    /** 文件录制总时长(秒) */
    val durationSeconds: Double
        get() = recordCount * recordDurationSeconds
}
