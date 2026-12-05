package com.chuckiefan.somnipap.edf.biz.bo

/** EDF+ 标注的解析结果;起始与时长以秒为单位,相对录制起点 */
data class EdfAnnotationBo(
    val onsetSeconds: Double,
    /** 标注未给出时长时为 null */
    val durationSeconds: Double?,
    val text: String,
)
