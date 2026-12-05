package com.chuckiefan.somnipap.edf.biz.bo

/** 解析完成后的 EDF 文件:文件字节、主头与记录布局;数据信号与标注通道按文件中的顺序分列 */
class EdfFileBo(
    val bytes: ByteArray,
    val main: EdfMainHeaderBo,
    val dataSignals: List<EdfDataSignalBo>,
    val annotationSignals: List<EdfSignalSpanBo>,
    /** 单条数据记录的字节数 */
    val recordSize: Int,
)
