package com.chuckiefan.somnipap.resmed.biz.bo

/** 扫描出的 STR 汇总文件(全卡唯一,文件名不带时间戳) */
data class ScannedStrFileBo(
    val relativePath: String,
    val crcPresent: Boolean,
)

/** 扫描出的一个分夜数据文件 */
data class ScannedFileBo(
    val relativePath: String,
    val stamp: FileStampBo,
    val crcPresent: Boolean,
)

/** SD 卡扫描结果 */
data class ScanResultBo(
    val strFile: ScannedStrFileBo?,
    val dataFiles: List<ScannedFileBo>,
    /** 不参与解析的非数据文件(校验文件、设备日志等) */
    val skippedFiles: List<String>,
)
