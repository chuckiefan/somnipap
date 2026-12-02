package com.chuckiefan.somnipap.resmed.biz.wrapper

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/** SD 卡文件访问异常 */
class SdCardAccessException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

/**
 * 卡文件系统的访问封装:目录遍历与存在性检查。
 * 文件系统属于本项目之外的外部系统,访问代码按约定收拢在 wrapper 包。
 */
class SdCardFileWrapper(
    private val cardRoot: Path,
) {
    /** 卡上全部常规文件的相对路径(以 / 分隔),目录本身不出现在结果中 */
    fun listFiles(): List<String> {
        if (!Files.isDirectory(cardRoot)) {
            return emptyList()
        }
        return try {
            Files.walk(cardRoot).use { stream ->
                stream
                    .filter { Files.isRegularFile(it) }
                    .map { cardRoot.relativize(it).toString().replace('\\', '/') }
                    .sorted()
                    .toList()
            }
        } catch (e: IOException) {
            throw SdCardAccessException("SD 卡目录遍历失败: $cardRoot: ${e.message}", e)
        }
    }
}
