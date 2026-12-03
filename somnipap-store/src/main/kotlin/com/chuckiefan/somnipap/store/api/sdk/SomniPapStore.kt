package com.chuckiefan.somnipap.store.api.sdk

import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.store.biz.bo.ImportReportBo
import com.chuckiefan.somnipap.store.biz.manager.ImportManager
import com.chuckiefan.somnipap.store.biz.manager.QueryManager
import com.chuckiefan.somnipap.store.biz.param.ImportParam
import com.chuckiefan.somnipap.store.biz.wrapper.DatabaseWrapper
import java.nio.file.Files
import java.nio.file.Path

/**
 * 夜息本地存储门面:SQLite 建库迁移、导入管道与查询接口的库形态入口。
 * 构造即完成结构迁移与归档目录准备;连接按操作打开关闭,门面不持有资源。
 */
class SomniPapStore(dbPath: Path, val archiveDir: Path) {
    private val database = DatabaseWrapper(dbPath)

    init {
        database.migrate()
        Files.createDirectories(archiveDir)
    }

    /**
     * 全卡导入:按源指纹增量跳过,文件粒度合并,[force] 时强制重扫。
     * 卡上文件的哈希与归档复制以 [cardRoot] 为来源。
     */
    fun import(cardRoot: Path, inventory: CardInventory, force: Boolean = false): ImportReportBo =
        ImportManager(database).import(ImportParam(cardRoot, inventory, archiveDir, force))

    /** 查询接口:命令行核对命令与 MCP 查询工具共用同一实现 */
    fun query(): SessionQuery = QueryManager(database)

    /** 打开数据库连接(内部使用;调用方负责关闭) */
    internal fun openConnection() = database.open()
}
