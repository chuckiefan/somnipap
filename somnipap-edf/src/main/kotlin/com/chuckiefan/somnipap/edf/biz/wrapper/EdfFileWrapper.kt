package com.chuckiefan.somnipap.edf.biz.wrapper

import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/** EDF 文件的文件系统访问封装:一次性读入全部字节。文件系统属于本项目之外的外部系统,访问代码按约定收拢在 wrapper 包。 */
class EdfFileWrapper {
    /** 读入文件全部字节;文件不存在、不是常规文件或读取失败时抛出 EdfReadException */
    fun readAllBytes(path: Path): ByteArray {
        if (!Files.isRegularFile(path)) {
            throw EdfReadException("EDF 文件打开失败: 文件不存在或不是常规文件: $path")
        }
        return try {
            Files.readAllBytes(path)
        } catch (e: IOException) {
            throw EdfReadException("EDF 文件打开失败: $path: ${e.message}", e)
        }
    }
}
