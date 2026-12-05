package com.chuckiefan.somnipap.cli.biz.wrapper

import tools.jackson.dataformat.toml.TomlMapper
import java.nio.file.Files
import java.nio.file.Path

/**
 * 配置文件(~/.somnipap/config.toml)读取封装:缺文件时返回空配置。
 * 配置文件属于外部输入,解析经 wrapper 收拢;键缺失按 null 交由上层取默认值。
 */
class ConfigFileWrapper(private val configFile: Path) {
    /** 读取配置键值;文件不存在时返回空表 */
    fun read(): Map<String, String> {
        if (!Files.isRegularFile(configFile)) {
            return emptyMap()
        }
        val root = TomlMapper.shared().readValue(Files.readString(configFile), Map::class.java)
        val values = LinkedHashMap<String, String>()
        scalar(root, KEY_DB_PATH)?.let { values[KEY_DB_PATH] = it }
        scalar(root, KEY_ARCHIVE_DIR)?.let { values[KEY_ARCHIVE_DIR] = it }
        (root[SECTION_IMPORT] as? Map<*, *>)?.let { section ->
            scalar(section, KEY_DEFAULT_CARD)?.let { values[KEY_DEFAULT_CARD] = it }
        }
        (root[SECTION_MCP] as? Map<*, *>)?.let { section ->
            scalar(section, KEY_TRANSPORT)?.let { values[KEY_TRANSPORT] = it }
        }
        return values
    }

    /* 标量取值(字符串形态) */
    private fun scalar(map: Map<*, *>, key: String): String? = (map[key] as? String)?.takeIf { it.isNotBlank() }

    private companion object {
        const val KEY_DB_PATH = "db_path"
        const val KEY_ARCHIVE_DIR = "archive_dir"
        const val SECTION_IMPORT = "import"
        const val KEY_DEFAULT_CARD = "default_card"
        const val SECTION_MCP = "mcp"
        const val KEY_TRANSPORT = "transport"
    }
}
