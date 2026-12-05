package com.chuckiefan.somnipap.resmed.biz.exceptions

/** STR.edf 存在但无法解析:文件损坏、非 EDF 结构或缺少序列号(SRN)字段 */
class StrReadException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)
