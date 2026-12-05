package com.chuckiefan.somnipap.cli.biz.action

import com.chuckiefan.somnipap.cli.biz.param.AppConfigParam
import com.chuckiefan.somnipap.cli.biz.wrapper.ConfigFileWrapper
import java.nio.file.Path

/** 配置加载:默认值 → 配置文件(~/.somnipap/config.toml),命令行覆盖由调用方施加 */
class LoadConfigAction {
    /** 加载配置(configFile 传入以便测试注入) */
    fun load(configFile: Path = DEFAULT_CONFIG_FILE): AppConfigParam {
        val values = ConfigFileWrapper(configFile).read()
        return AppConfigParam(
            dbPath = expand(values[KEY_DB_PATH] ?: DEFAULT_DB_PATH),
            archiveDir = expand(values[KEY_ARCHIVE_DIR] ?: DEFAULT_ARCHIVE_DIR),
            defaultCard = values[KEY_DEFAULT_CARD]?.let { expand(it) },
            transport = values[KEY_TRANSPORT] ?: DEFAULT_TRANSPORT,
        )
    }

    /* 展开 ~ 为用户主目录 */
    private fun expand(path: String): Path = Path.of(path.expandTilde())

    /* 覆盖配置文件读到的默认卡目录 */
    private fun String.expandTilde(): String = if (this == "~" || startsWith("~/")) {
        System.getProperty("user.home") + substring(1)
    } else {
        this
    }

    private companion object {
        val DEFAULT_CONFIG_FILE: Path = Path.of(System.getProperty("user.home"), ".somnipap", "config.toml")

        const val KEY_DB_PATH = "db_path"
        const val KEY_ARCHIVE_DIR = "archive_dir"
        const val KEY_DEFAULT_CARD = "default_card"
        const val KEY_TRANSPORT = "transport"

        val DEFAULT_DB_PATH: String = Path.of(System.getProperty("user.home"), ".somnipap", "somnipap.db").toString()
        val DEFAULT_ARCHIVE_DIR: String = Path.of(System.getProperty("user.home"), ".somnipap", "archive").toString()
        const val DEFAULT_TRANSPORT = "stdio"
    }
}
