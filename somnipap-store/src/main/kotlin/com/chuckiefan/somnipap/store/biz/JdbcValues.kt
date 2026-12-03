package com.chuckiefan.somnipap.store.biz

import com.chuckiefan.somnipap.store.biz.exceptions.StoreException
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Types
import java.time.LocalDateTime

/* 可空列写入与读取的统一装箱拆箱(顶层扩展函数,供 mapper 层共用) */

/** 写入可空 Double;null 按 SQL NULL 处理 */
fun PreparedStatement.setDoubleOrNull(index: Int, value: Double?) {
    if (value == null) {
        setNull(index, Types.REAL)
    } else {
        setDouble(index, value)
    }
}

/** 写入可空 Long */
fun PreparedStatement.setLongOrNull(index: Int, value: Long?) {
    if (value == null) {
        setNull(index, Types.INTEGER)
    } else {
        setLong(index, value)
    }
}

/** 写入可空 Int */
fun PreparedStatement.setIntOrNull(index: Int, value: Int?) {
    if (value == null) {
        setNull(index, Types.INTEGER)
    } else {
        setInt(index, value)
    }
}

/** 写入可空文本 */
fun PreparedStatement.setStringOrNull(index: Int, value: String?) {
    if (value == null) {
        setNull(index, Types.VARCHAR)
    } else {
        setString(index, value)
    }
}

/** 写入时刻列(ISO-8601 文本) */
fun PreparedStatement.setDateTime(index: Int, value: LocalDateTime) {
    setString(index, value.toString())
}

/** 写入可空时刻列 */
fun PreparedStatement.setDateTimeOrNull(index: Int, value: LocalDateTime?) {
    setStringOrNull(index, value?.toString())
}

/** 读取可空 Double */
fun ResultSet.getDoubleOrNull(column: String): Double? = getDouble(column).takeIf { !wasNull() }

/** 读取可空 Long */
fun ResultSet.getLongOrNull(column: String): Long? = getLong(column).takeIf { !wasNull() }

/** 读取可空 Int */
fun ResultSet.getIntOrNull(column: String): Int? = getInt(column).takeIf { !wasNull() }

/** 读取可空文本 */
fun ResultSet.getStringOrNull(column: String): String? = getString(column)

/** 读取时刻列 */
fun ResultSet.getDateTime(column: String): LocalDateTime = LocalDateTime.parse(getString(column))

/** 读取可空时刻列 */
fun ResultSet.getDateTimeOrNull(column: String): LocalDateTime? = getString(column)?.let { LocalDateTime.parse(it) }

/** 布尔列按 0/1 存储 */
fun ResultSet.getBooleanByInt(column: String): Boolean = getInt(column) != 0

/** 布尔列写入 0/1 */
fun PreparedStatement.setBooleanAsInt(index: Int, value: Boolean) {
    setInt(index, if (value) 1 else 0)
}

/** 将 SQLException 翻译为 StoreException 的统一入口(供 mapper 捕获翻译) */
fun translateSql(action: String, cause: SQLException): StoreException = StoreException("$action 失败: ${cause.message}", cause)
