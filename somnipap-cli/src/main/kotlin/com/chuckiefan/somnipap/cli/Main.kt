package com.chuckiefan.somnipap.cli

import com.chuckiefan.somnipap.cli.api.cli.ImportCommand
import picocli.CommandLine
import picocli.CommandLine.Command
import kotlin.system.exitProcess

/** 夜息命令行入口:somnipap <子命令> */
@Command(name = "somnipap", description = ["夜息:睡眠呼吸机数据中枢"], subcommands = [ImportCommand::class])
class Main

fun main(args: Array<String>) {
    @Suppress("SpreadOperator")
    exitProcess(CommandLine(Main()).execute(*args))
}
