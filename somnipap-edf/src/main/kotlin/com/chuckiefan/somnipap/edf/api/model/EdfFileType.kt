package com.chuckiefan.somnipap.edf.api.model

/**
 * EDF 文件类型。EDF 为 16 位数据,EDF+ 在其上扩展了标注通道;
 * 连续(EDF+C)与不连续(EDF+D)两种 EDF+ 同归 EDF_PLUS。本模块只读 EDF 家族,不读 24 位的 BDF。
 */
enum class EdfFileType {
    EDF,
    EDF_PLUS,
}
