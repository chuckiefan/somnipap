package com.chuckiefan.somnipap.edf.biz.manager

import com.chuckiefan.somnipap.edf.biz.action.EdfAnnotationParseAction
import com.chuckiefan.somnipap.edf.biz.action.EdfHeaderParseAction
import com.chuckiefan.somnipap.edf.biz.action.EdfLayoutAction
import com.chuckiefan.somnipap.edf.biz.action.EdfSignalHeaderParseAction
import com.chuckiefan.somnipap.edf.biz.bo.EdfParsedFileBo

/**
 * EDF 文件解析编排:主头、信号子头、记录布局逐级解析,随后读出全部标注。
 * 任一步不合式即抛出 EdfReadException,文件整体拒收。
 */
class EdfFileParseManager {
    /** 解析整个文件的字节;内容不合式时抛出 EdfReadException */
    fun parse(bytes: ByteArray): EdfParsedFileBo {
        val main = EdfHeaderParseAction().parse(bytes)
        val rawSignals = EdfSignalHeaderParseAction().parse(bytes, main.signalCount)
        val file = EdfLayoutAction().build(bytes, main, rawSignals)
        return EdfParsedFileBo(file, EdfAnnotationParseAction().parseAll(file))
    }
}
