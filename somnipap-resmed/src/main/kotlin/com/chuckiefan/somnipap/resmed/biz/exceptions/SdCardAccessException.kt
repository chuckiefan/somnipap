package com.chuckiefan.somnipap.resmed.biz.exceptions

/** SD 卡目录遍历失败:读取卡上文件清单时发生 I/O 错误(卡根目录不存在不抛出,按空卡处理) */
class SdCardAccessException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
