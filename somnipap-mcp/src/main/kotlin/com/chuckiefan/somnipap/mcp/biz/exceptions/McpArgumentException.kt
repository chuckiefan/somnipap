package com.chuckiefan.somnipap.mcp.biz.exceptions

/** 工具入参不合法:解析失败、枚举未知或超出上限时抛出,由工具层翻译为统一错误结构 */
class McpArgumentException(
    message: String,
    /** 给模型的可执行下一步提示 */
    val hint: String,
) : RuntimeException(message)
