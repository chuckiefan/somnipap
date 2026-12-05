package com.chuckiefan.somnipap.edf.api.model

/**
 * EDF 文件类型。EDF 为 16 位数据,EDF+ 在其上扩展了标注通道;
 * BDF/BDF+ 为 24 位数据的同类格式。S10 的全部数据文件为 EDF/EDF+。
 */
enum class EdfFileType {
    EDF,
    EDF_PLUS,
    BDF,
    BDF_PLUS,
}
