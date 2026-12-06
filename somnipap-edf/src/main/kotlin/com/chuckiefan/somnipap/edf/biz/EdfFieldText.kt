package com.chuckiefan.somnipap.edf.biz

import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException

/**
 * EDF 头部定长字段的读取工具(无状态纯函数):按偏移与宽度取出文本并解析为数字。
 * 文本按 UTF-8 解码(非法字节替换为 U+FFFD)并去掉首尾空白,不要求可打印 ASCII。
 */
object EdfFieldText {
    /** 头部里的一个定长字段 */
    data class Field(
        val offset: Int,
        val length: Int,
        /** 字段名,出错时报告用 */
        val label: String,
    )

    /** 字段原文 */
    fun text(bytes: ByteArray, field: Field): String =
        bytes.copyOfRange(field.offset, field.offset + field.length).toString(Charsets.UTF_8).trim()

    /** 字段整数;不是整数时抛出 EdfReadException */
    fun integer(bytes: ByteArray, field: Field): Int =
        text(bytes, field).toIntOrNull() ?: throw EdfReadException("EDF 文件格式错误: ${field.label}不是整数: '${text(bytes, field)}'")

    /** 字段小数;不是数字,或是 NaN、无穷这类非有限值时抛出 EdfReadException */
    fun decimal(bytes: ByteArray, field: Field): Double {
        val text = text(bytes, field)
        val value = text.toDoubleOrNull()
        if (value == null || !value.isFinite()) {
            throw EdfReadException("EDF 文件格式错误: ${field.label}不是有限数字: '$text'")
        }
        return value
    }
}
