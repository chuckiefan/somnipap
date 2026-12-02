package com.chuckiefan.somnipap.resmed.biz.action

import com.chuckiefan.somnipap.resmed.biz.DatalogFileName
import com.chuckiefan.somnipap.resmed.biz.bo.ScanResultBo
import com.chuckiefan.somnipap.resmed.biz.bo.ScannedFileBo
import com.chuckiefan.somnipap.resmed.biz.bo.ScannedStrFileBo
import com.chuckiefan.somnipap.resmed.biz.wrapper.SdCardFileWrapper

/**
 * SD 卡扫描:根目录 STR.edf 与 DATALOG 日期目录下的分夜数据文件,
 * 按文件名解析时间戳与类型,记录同名 .crc 的存在性(内容格式待实测)。
 */
class SdCardScanAction(
    private val files: SdCardFileWrapper,
) {
    fun scan(): ScanResultBo {
        val allFiles = files.listFiles().toSet()
        var strFile: ScannedStrFileBo? = null
        val dataFiles = ArrayList<ScannedFileBo>()
        val skippedFiles = ArrayList<String>()
        allFiles.forEach { relativePath ->
            if (relativePath == STR_FILE) {
                strFile = ScannedStrFileBo(relativePath, crcExists(allFiles, relativePath))
                return@forEach
            }
            val stamp = DatalogFileName.parse(relativePath.substringAfterLast('/'))
            if (stamp != null) {
                dataFiles += ScannedFileBo(relativePath, stamp, crcExists(allFiles, relativePath))
            } else {
                skippedFiles += relativePath
            }
        }
        return ScanResultBo(strFile, dataFiles, skippedFiles)
    }

    /* 同名 .crc 的存在性(STR.edf 的校验文件是 STR.crc);内容格式待实测,当前只做存在性检查 */
    private fun crcExists(
        allFiles: Set<String>,
        edfRelativePath: String,
    ): Boolean {
        val crcPath = edfRelativePath.replace(Regex("\\.edf$"), ".crc")
        return crcPath in allFiles
    }

    private companion object {
        const val STR_FILE = "STR.edf"
    }
}
