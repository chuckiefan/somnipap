package com.chuckiefan.somnipap.store.biz.mapper

import com.chuckiefan.somnipap.store.biz.translateSql
import java.sql.PreparedStatement
import java.sql.SQLException

/** insert 后读取自增主键的小工具(mapper 层共用) */
object GeneratedKeysMapper {
    /** 读取刚执行完的 INSERT 的自增主键 */
    fun longOf(statement: PreparedStatement, table: String): Long = try {
        statement.generatedKeys.use { keys ->
            keys.next()
            keys.getLong(1)
        }
    } catch (e: SQLException) {
        throw translateSql("$table 主键读取", e)
    }
}
