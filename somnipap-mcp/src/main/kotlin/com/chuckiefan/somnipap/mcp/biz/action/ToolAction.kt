package com.chuckiefan.somnipap.mcp.biz.action

import io.modelcontextprotocol.spec.McpSchema

/** 工具动作的公共形态(服务装配按名分发) */
interface ToolAction {
    /** 执行工具调用 */
    fun call(args: Map<String, Any?>): McpSchema.CallToolResult
}
