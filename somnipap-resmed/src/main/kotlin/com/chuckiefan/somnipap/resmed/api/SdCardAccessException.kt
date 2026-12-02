package com.chuckiefan.somnipap.resmed.api

/** SD 卡文件访问失败:目录不存在或遍历出错 */
class SdCardAccessException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
