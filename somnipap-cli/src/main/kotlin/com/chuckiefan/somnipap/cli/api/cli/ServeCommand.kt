package com.chuckiefan.somnipap.cli.api.cli

import com.chuckiefan.somnipap.cli.biz.action.LoadConfigAction
import com.chuckiefan.somnipap.mcp.api.sdk.serveStdio
import com.chuckiefan.somnipap.store.api.sdk.SomniPapStore
import picocli.CommandLine
import picocli.CommandLine.Command
import picocli.CommandLine.Option
import picocli.CommandLine.ParameterException
import picocli.CommandLine.Spec

/** somnipap serve:启动 MCP 服务(stdio 传输,客户端经标准输入输出通信) */
@Command(mixinStandardHelpOptions = true, name = "serve", description = ["启动 MCP 服务(stdio 传输;HTTP 为后续版本预留)"])
class ServeCommand : Runnable {
    @Spec
    lateinit var spec: CommandLine.Model.CommandSpec

    @Option(names = ["--db"], description = ["数据库文件路径(覆盖配置)"])
    var db: java.nio.file.Path? = null

    @Option(names = ["--transport"], description = ["传输方式:stdio | http(缺省取配置 mcp.transport,再缺省 stdio)"])
    var transport: String? = null

    override fun run() {
        val config = LoadConfigAction().load()
        val mode = transport ?: config.transport ?: "stdio"
        if (!mode.equals("stdio", ignoreCase = true)) {
            throw ParameterException(
                spec.commandLine(),
                "暂只支持 stdio 传输,收到:$mode(HTTP 为阶段 6 预留)",
            )
        }
        val store = SomniPapStore(db ?: config.dbPath)
        serveStdio(store.query())
    }
}
