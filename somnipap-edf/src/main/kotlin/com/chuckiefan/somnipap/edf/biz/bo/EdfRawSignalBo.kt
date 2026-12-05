package com.chuckiefan.somnipap.edf.biz.bo

/** 信号子头的取值,含 EDF+ 标注通道 */
data class EdfRawSignalBo(
    /** 信号在文件中的序号,从 0 起 */
    val fileIndex: Int,
    val label: String,
    val transducer: String,
    val physicalUnit: String,
    val physicalMinimum: Double,
    val physicalMaximum: Double,
    val digitalMinimum: Int,
    val digitalMaximum: Int,
    val preFiltering: String,
    val samplesPerRecord: Int,
    val reserved: String,
) {
    /** 是否为 EDF+ 标注通道 */
    val isAnnotation: Boolean
        get() = label == ANNOTATION_LABEL

    private companion object {
        const val ANNOTATION_LABEL = "EDF Annotations"
    }
}
