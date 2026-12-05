package com.chuckiefan.somnipap.cli.biz.param

import java.nio.file.Path

/** 应用配置(默认值 → 配置文件 → 命令行覆盖,优先级依次升高) */
data class AppConfigParam(
    /** SQLite 数据库路径 */
    val dbPath: Path,
    /** 原始文件归档目录 */
    val archiveDir: Path,
    /** 默认 SD 卡根目录(未在命令行给出 --card 时使用);未配置为 null */
    val defaultCard: Path?,
    /** MCP 传输方式:stdio | http */
    val transport: String,
)
