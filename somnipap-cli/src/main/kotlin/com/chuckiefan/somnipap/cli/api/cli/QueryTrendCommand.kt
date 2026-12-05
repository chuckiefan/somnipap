package com.chuckiefan.somnipap.cli.api.cli

import com.chuckiefan.somnipap.cli.biz.action.LoadConfigAction
import com.chuckiefan.somnipap.cli.biz.action.RenderTrendAction
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.store.api.sdk.SomniPapStore
import picocli.CommandLine
import picocli.CommandLine.Command
import picocli.CommandLine.Model.CommandSpec
import picocli.CommandLine.Option
import picocli.CommandLine.ParameterException
import picocli.CommandLine.Parameters
import picocli.CommandLine.Spec
import java.nio.file.Path
import java.time.LocalDate

/** query trend <日期>:聚合趋势序列 */
@Command(mixinStandardHelpOptions = true, name = "trend", description = ["聚合趋势:按分钟区间归并的通道序列"])
class QueryTrendCommand : Runnable {
    @Spec
    lateinit var spec: CommandSpec

    @Parameters(index = "0", description = ["治疗日(yyyy-MM-dd,正午切分)"])
    lateinit var date: LocalDate

    @Option(names = ["--interval"], description = ["聚合区间(分钟)"], defaultValue = "5")
    var interval: Int = DEFAULT_INTERVAL

    @Option(
        names = ["--channels"],
        description = ["通道名(逗号分隔,枚举名,如 leak,therapy_pressure;缺省漏气+治疗压力+分钟通气量)"],
        defaultValue = "leak,therapy_pressure,minute_ventilation",
        split = ",",
    )
    lateinit var channels: List<String>

    @Option(names = ["--db"], description = ["数据库文件路径(覆盖配置)"])
    var db: Path? = null

    override fun run() {
        if (interval < 1) {
            throw ParameterException(spec.commandLine(), "聚合区间须为正整数,收到:$interval")
        }
        val store = SomniPapStore(db ?: LoadConfigAction().load().dbPath)
        val set =
            store.query().trendSeries(date, parseChannels(), interval)
                ?: throw CommandLine.ExecutionException(spec.commandLine(), "该夜无数据:$date")
        RenderTrendAction().render(set).forEach { line -> spec.commandLine().out.println(line) }
    }

    private companion object {
        const val DEFAULT_INTERVAL = 5
    }

    /* 通道名解析(大小写不敏感;未知名直接报错) */
    private fun parseChannels(): List<TrendChannel> = channels
        .map { name ->
            TrendChannel.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?: throw ParameterException(spec.commandLine(), "未知通道:$name(可选:${TrendChannel.entries.joinToString(",") { it.name }})")
        }.distinct()
}
