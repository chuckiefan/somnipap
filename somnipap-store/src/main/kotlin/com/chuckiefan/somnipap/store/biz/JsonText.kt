package com.chuckiefan.somnipap.store.biz

/** 极简 JSON 文本生成:raw_json 兜底列只承载扁平的字段-值对,
 * 值为字符串、数值或 null,不需要完整 JSON 库(纯函数,供 factory 与 action 共用)。
 */
object JsonText {
    /** 扁平对象序列化;字段顺序按传入顺序 */
    fun obj(vararg fields: Pair<String, Any?>): String = obj(fields.toList())

    /** 扁平对象序列化(列表形态,免变参数组拷贝) */
    fun obj(fields: List<Pair<String, Any?>>): String =
        fields.joinToString(",", "{", "}") { (name, value) -> "${quote(name)}:${value(value)}" }

    /* 值的序列化:字符串加引号转义,数值原样,null 空值 */
    private fun value(value: Any?): String = when (value) {
        null -> "null"
        is String -> quote(value)
        is Double -> finite(value)
        is Int, is Long -> value.toString()
        is Boolean -> value.toString()
        else -> quote(value.toString())
    }

    /* 非有限浮点数(NaN/无穷)不是合法 JSON,按 null 落库 */
    private fun finite(value: Double): String = if (value.isFinite()) value.toString() else "null"

    /* 字符串转义:引号、反斜杠与控制字符 */
    private fun quote(text: String): String {
        val escaped = buildString {
            text.forEach { ch ->
                when (ch) {
                    '"' -> append("\\\"")

                    '\\' -> append("\\\\")

                    '\n' -> append("\\n")

                    '\r' -> append("\\r")

                    '\t' -> append("\\t")

                    else ->
                        if (ch < ' ') {
                            append("\\u%04x".format(ch.code))
                        } else {
                            append(ch)
                        }
                }
            }
        }
        return "\"$escaped\""
    }
}
