package com.chuckiefan.somnipap.store.api.sdk

import com.chuckiefan.somnipap.store.biz.wrapper.DatabaseWrapper
import java.nio.file.Files
import java.nio.file.Path

/**
 * 夜息本地存储门面:SQLite 建库迁移、导入管道与查询接口的库形态入口。
 * 构造即完成结构迁移与归档目录准备;连接按操作打开关闭,门面本身不持有资源。
 */
class SomniPapStore(
    dbPath: Path,
    val archiveDir: Path,
) {
    private val database = DatabaseWrapper(dbPath)

    init {
        database.migrate()
        Files.createDirectories(archiveDir)
    }

    /** 打开数据库连接(内部使用;调用方负责关闭) */
    internal fun openConnection() = database.open()
}
