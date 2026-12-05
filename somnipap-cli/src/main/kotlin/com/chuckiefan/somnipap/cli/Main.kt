package com.chuckiefan.somnipap.cli

import com.chuckiefan.somnipap.cli.api.cli.DoctorCommand
import com.chuckiefan.somnipap.cli.api.cli.ImportCommand
import com.chuckiefan.somnipap.cli.api.cli.InfoCommand
import com.chuckiefan.somnipap.cli.api.cli.QueryCommand
import com.chuckiefan.somnipap.cli.api.cli.ServeCommand
import picocli.CommandLine
import picocli.CommandLine.Command
import kotlin.system.exitProcess

/** 夜息命令行入口:somnipap <子命令> */
@Command(
    name = "somnipap",
    description = ["夜息:睡眠呼吸机数据中枢"],
    version = ["夜息 SomniPAP 0.1.0"],
    mixinStandardHelpOptions = true,
    subcommands = [ImportCommand::class, QueryCommand::class, InfoCommand::class, DoctorCommand::class, ServeCommand::class],
)
class Main

fun main(args: Array<String>) {
    val commandLine = CommandLine(Main())
    commandLine.executionExceptionHandler = messageOnlyHandler()
    @Suppress("SpreadOperator")
    exitProcess(commandLine.execute(*args))
}

/* 运行期错误只呈现消息(库路径错误、导入失败等),不打栈回溯;测试与正式入口共用同一处理器 */
internal fun messageOnlyHandler(): CommandLine.IExecutionExceptionHandler = CommandLine.IExecutionExceptionHandler { ex, cmd, _ ->
    cmd.err.println("执行失败:${ex.message ?: ex::class.simpleName}")
    1
}
