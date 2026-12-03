package com.chuckiefan.somnipap.cli.api.cli

import com.chuckiefan.somnipap.cli.biz.action.LoadConfigAction
import com.chuckiefan.somnipap.cli.biz.action.RenderNightAction
import com.chuckiefan.somnipap.store.api.sdk.SomniPapStore
import picocli.CommandLine.Command
import picocli.CommandLine.Model.CommandSpec
import picocli.CommandLine.Option
import picocli.CommandLine.ParameterException
import picocli.CommandLine.Parameters
import picocli.CommandLine.Spec
import java.nio.file.Path
import java.time.LocalDate

/** query night <日期>:单夜详情 */
@Command(mixinStandardHelpOptions = true, name = "night", description = ["单夜详情:汇总指标、治疗设置与数据概况"])
class QueryNightCommand : Runnable {
    @Spec
    lateinit var spec: CommandSpec

    @Parameters(index = "0", description = ["治疗日(yyyy-MM-dd,正午切分)"])
    lateinit var date: LocalDate

    @Option(names = ["--db"], description = ["数据库文件路径(覆盖配置)"])
    var db: Path? = null

    override fun run() {
        val store = SomniPapStore(db ?: LoadConfigAction().load().dbPath)
        val detail = store.query().sessionDetail(date) ?: throw ParameterException(spec.commandLine(), "该夜无数据:$date")
        RenderNightAction().render(detail).forEach { line -> spec.commandLine().out.println(line) }
    }
}
