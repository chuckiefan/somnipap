package com.chuckiefan.somnipap.edf.api.model

/** EDF/EDF+ 信号子头(每信号 256 字节)解析结果。 */
data class EdfSignal(
    /** 信号在文件中的序号,从 0 起 */
    val index: Int,
    /** 信号标签;设备本地化语言会体现在这里(中文设备的标签是中文) */
    val label: String,
    val transducer: String,
    val physicalUnit: String,
    val physicalMinimum: Double,
    val physicalMaximum: Double,
    val digitalMinimum: Int,
    val digitalMaximum: Int,
    val preFiltering: String,
    /** 每条数据记录中该信号的采样数 */
    val samplesPerRecord: Int,
    /** 全文件该信号的采样总数,等于 samplesPerRecord × recordCount */
    val totalSamples: Long,
    /** 采样率(赫兹),等于 samplesPerRecord ÷ 单记录时长 */
    val sampleRateHz: Double,
    val reserved: String,
)
