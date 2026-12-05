package com.chuckiefan.somnipap.cli.api.cli

import com.chuckiefan.somnipap.cli.biz.action.LoadConfigAction
import com.chuckiefan.somnipap.cli.biz.action.RenderEventsAction
import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.query.EventQuery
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

/** query events <日期>:呼吸事件清单 */
@Command(mixinStandardHelpOptions = true, name = "events", description = ["呼吸事件清单:时刻、类型与时长"])
class QueryEventsCommand : Runnable {
    @Spec
    lateinit var spec: CommandSpec

    @Parameters(index = "0", description = ["治疗日(yyyy-MM-dd,正午切分)"])
    lateinit var date: LocalDate

    @Option(names = ["--type"], description = ["事件类型过滤(枚举名,如 OBSTRUCTIVE_APNEA)"])
    var type: String? = null

    @Option(names = ["--limit"], description = ["返回条数上限"], defaultValue = "200")
    var limit: Int = DEFAULT_LIMIT

    @Option(names = ["--db"], description = ["数据库文件路径(覆盖配置)"])
    var db: Path? = null

    override fun run() {
        if (limit < 1) {
            throw ParameterException(spec.commandLine(), "条数上限须为正整数,收到:$limit")
        }
        val store = SomniPapStore(db ?: LoadConfigAction().load().dbPath)
        val page = store.query().events(EventQuery(date, parseType(), limit))
        if (page.total == 0 && store.query().sessionDetail(date) == null) {
            throw CommandLine.ExecutionException(spec.commandLine(), "该夜无数据:$date")
        }
        RenderEventsAction().render(page).forEach { line -> spec.commandLine().out.println(line) }
    }

    /* 类型解析(未知名直接报错) */
    private companion object {
        const val DEFAULT_LIMIT = 200
    }

    private fun parseType(): RespiratoryEventType? {
        val name = type ?: return null
        return RespiratoryEventType.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: throw ParameterException(
                spec.commandLine(),
                "未知事件类型:$name(可选:${RespiratoryEventType.entries.joinToString(",") { it.name }})",
            )
    }
}
