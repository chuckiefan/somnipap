package com.chuckiefan.somnipap.store.biz.exceptions

/** 本地存储访问失败:建库迁移、导入写入或查询读取时的数据库与归档 I/O 错误 */
class StoreException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
