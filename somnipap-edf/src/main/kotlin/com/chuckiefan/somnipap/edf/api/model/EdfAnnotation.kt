package com.chuckiefan.somnipap.edf.api.model

/** EDF+ 标注:一个带起始时刻(可带时长)的文本说明,如呼吸事件标注。 */
data class EdfAnnotation(
    /** 起始时刻,相对录制起点的秒数 */
    val onsetSeconds: Double,
    /** 时长秒数;null 表示标注未给出时长(EDF+ 约定的空时长) */
    val durationSeconds: Double?,
    /** 标注文本 */
    val text: String,
)
