package com.chuckiefan.somnipap.cli.api.cli

import picocli.CommandLine.Command

/** somnipap query:人工核对查询(夜详情 / 趋势 / 事件) */
@Command(
    mixinStandardHelpOptions = true,
    name = "query",
    description = ["人工核对查询:query night <日期> / query trend <日期> / query events <日期>"],
    subcommands = [QueryNightCommand::class, QueryTrendCommand::class, QueryEventsCommand::class],
)
class QueryCommand
