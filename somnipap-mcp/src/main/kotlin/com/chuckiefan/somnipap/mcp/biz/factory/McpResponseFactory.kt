package com.chuckiefan.somnipap.mcp.biz.factory

import com.chuckiefan.somnipap.mcp.biz.exceptions.McpArgumentException
import io.modelcontextprotocol.spec.McpSchema
import tools.jackson.databind.json.JsonMapper

/**
 * 工具响应装配:JSON 文本内容 + 统一错误结构(规划 7.3 节)。
 * 数值字段的单位经 payload 里的 "units" 表给出,模型无需猜测。
 */
object McpResponseFactory {
    private val mapper: JsonMapper = JsonMapper.builder().build()

    /** 成功响应(payload 直接序列化) */
    fun ok(payload: Map<String, Any?>): McpSchema.CallToolResult =
        McpSchema.CallToolResult.builder().addTextContent(mapper.writeValueAsString(payload)).build()

    /** 入参错误:isError 标记 + hint 给出可执行的下一步 */
    fun argumentError(e: McpArgumentException): McpSchema.CallToolResult = error(
        ErrorBody(
            code = "invalid_arguments",
            message = e.message ?: "入参不合法",
            hint = e.hint,
            isError = true,
        ),
    )

    /** 查无数据:返回错误结构但不算工具失败,模型可据此换参数 */
    fun notFound(message: String, hint: String): McpSchema.CallToolResult = error(ErrorBody("not_found", message, hint, isError = false))

    /** 内部错误:工具实现抛出的未预期异常。原始异常文本只写 stderr 供本机诊断,
     *  回给模型的消息不带它(数据库驱动消息常含本地文件路径) */
    fun internalError(e: Exception): McpSchema.CallToolResult {
        System.err.println("somnipap: 工具执行失败: $e")
        return error(
            ErrorBody(
                code = "internal_error",
                message = "工具执行失败(${e.javaClass.simpleName})",
                hint = "稍后重试;仍失败请在本机运行 somnipap doctor 检查数据库",
                isError = true,
            ),
        )
    }

    /* 统一错误结构 */
    private fun error(body: ErrorBody): McpSchema.CallToolResult {
        val payload =
            mapOf(
                "error" to
                    mapOf(
                        "code" to body.code,
                        "message" to body.message,
                        "hint" to body.hint,
                    ),
            )
        return McpSchema.CallToolResult
            .builder()
            .addTextContent(mapper.writeValueAsString(payload))
            .isError(body.isError)
            .build()
    }

    /* 错误体载体 */
    private data class ErrorBody(val code: String, val message: String, val hint: String, val isError: Boolean)
}
