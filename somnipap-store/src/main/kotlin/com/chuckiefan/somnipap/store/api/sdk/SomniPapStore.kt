package com.chuckiefan.somnipap.store.api.sdk

import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.store.biz.bo.ImportReportBo
import com.chuckiefan.somnipap.store.biz.manager.ImportManager
import com.chuckiefan.somnipap.store.biz.manager.QueryManager
import com.chuckiefan.somnipap.store.biz.param.ImportParam
import com.chuckiefan.somnipap.store.biz.wrapper.DatabaseWrapper
import java.nio.file.Path
import java.time.LocalDate

/**
 * 夜息本地存储门面:SQLite 建库迁移、导入管道与查询接口的库形态入口。
 * 构造即完成结构迁移;连接按操作打开关闭,门面不持有资源。
 * 查询场景只给库路径;导入的归档目录在请求里给出(原始文件双轨留底)。
 */
class SomniPapStore(dbPath: Path) {
    private val database = DatabaseWrapper(dbPath)

    init {
        database.migrate()
    }

    /**
     * 全卡导入:按源指纹增量跳过,文件粒度合并,[ImportParam.force] 时强制重扫。
     * 卡上文件的哈希与归档复制以 [ImportParam.cardRoot] 为来源;样本经 [ImportParam.sampleLoader] 按序列现读。
     */
    fun import(request: ImportParam): ImportReportBo = ImportManager(database).import(request)

    /** 查询接口:命令行核对命令与 MCP 查询工具共用同一实现 */
    fun query(): SessionQuery = QueryManager(database)

    /** 数据库完整性问题清单(doctor 命令的体检项);空表示通过 */
    fun integrityIssues(): List<String> = QueryManager(database).integrityIssues()

    /** 全部未识别标签按治疗日归组(doctor 命令的数据库侧报告) */
    fun unknownLabelsByDate(): Map<LocalDate, List<UnknownLabel>> =
        QueryManager(database).unknownLabels().associate { it.sessionDate to it.labels }

    /** 打开数据库连接(内部使用;调用方负责关闭) */
    internal fun openConnection() = database.open()
}
