package com.chuckiefan.somnipap.store.biz.wrapper

import com.chuckiefan.somnipap.store.biz.exceptions.StoreException
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * 原始文件归档的写入封装:把卡上文件原样复制进本地归档目录。
 * 归档目录与数据库共同构成完整数据资产,数据库可随时从归档重建。
 */
class ArchiveWriterWrapper(cardRoot: Path, archiveRoot: Path) {
    /* 根目录取绝对规范形态,使越界断言(startsWith)对 ../ 形态可靠 */
    private val cardRoot = cardRoot.toAbsolutePath().normalize()

    private val archiveRoot = archiveRoot.toAbsolutePath().normalize()

    /** 复制归档文件(带 CRC 伴生文件),返回归档后的数据文件字节数;归档已存在同大小时跳过 */
    fun copyWithCrc(sourceRelative: String, targetRelative: String, bytes: Long): Long {
        copyOne(sourceRelative, targetRelative, bytes)
        val crcSource = sourceRelative.replaceSuffix(".edf", ".crc")
        if (Files.isRegularFile(cardRoot.resolve(crcSource))) {
            copyOne(crcSource, targetRelative.replaceSuffix(".edf", ".crc"), 0L)
        }
        return bytes
    }

    /* 单文件复制:目标已存在且同大小时视为已归档,跳过复制 */
    private fun copyOne(sourceRelative: String, targetRelative: String, expectedBytes: Long) {
        val source = cardRoot.resolve(sourceRelative).normalize()
        val target = archiveRoot.resolve(targetRelative).normalize()
        if (!source.startsWith(cardRoot) || !target.startsWith(archiveRoot)) {
            throw StoreException("归档路径越界,拒绝复制: $sourceRelative -> $targetRelative")
        }
        try {
            if (expectedBytes > 0 && Files.isRegularFile(target) && Files.size(target) == expectedBytes) {
                return
            }
            Files.createDirectories(target.toAbsolutePath().parent)
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING)
        } catch (e: IOException) {
            throw StoreException("归档复制失败: $sourceRelative -> $targetRelative: ${e.message}", e)
        }
    }

    /* 后缀替换 */
    private fun String.replaceSuffix(old: String, new: String): String = if (endsWith(old)) {
        substring(0, length - old.length) + new
    } else {
        this
    }
}
