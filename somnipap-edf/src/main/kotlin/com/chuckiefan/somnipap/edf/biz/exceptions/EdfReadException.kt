package com.chuckiefan.somnipap.edf.biz.exceptions

/** EDF 文件打开或读取失败:文件不存在、格式错误、读取越界等。 */
class EdfReadException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
