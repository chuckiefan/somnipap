package com.chuckiefan.somnipap.store.biz.wrapper

import com.chuckiefan.somnipap.store.biz.exceptions.StoreException
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/**
 * 卡文件系统的只读访问封装:内容读取、存在性检查与 CRC 伴生文件检查。
 * 文件系统属于本项目之外的外部系统,访问代码按约定收拢在 wrapper 包。
 */
class CardFileWrapper(private val cardRoot: Path) {
    /** 文件内容字节(哈希与归档复制共用) */
    fun readBytes(relativePath: String): ByteArray = try {
        Files.readAllBytes(cardRoot.resolve(relativePath))
    } catch (e: IOException) {
        throw StoreException("卡文件读取失败: $relativePath: ${e.message}", e)
    }

    /** 文件是否存在 */
    fun exists(relativePath: String): Boolean = Files.isRegularFile(cardRoot.resolve(relativePath))

    /** 同名 .crc 校验文件是否存在(crc 内容格式待实测,当前只做存在性检查) */
    fun crcPresent(relativePath: String): Boolean = exists(crcSiblingOf(relativePath))

    /* 同名 .crc 路径 */
    private fun crcSiblingOf(relativePath: String): String = relativePath.replaceSuffix(".edf", ".crc")

    /* 后缀替换(仅当原文件以后缀结尾时) */
    private fun String.replaceSuffix(old: String, new: String): String = if (endsWith(old)) {
        substring(0, length - old.length) + new
    } else {
        this
    }
}
