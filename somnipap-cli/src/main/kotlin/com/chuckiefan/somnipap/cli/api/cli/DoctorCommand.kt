package com.chuckiefan.somnipap.cli.api.cli

import com.chuckiefan.somnipap.cli.biz.action.DoctorCardAction
import com.chuckiefan.somnipap.cli.biz.action.LoadConfigAction
import com.chuckiefan.somnipap.cli.biz.param.AppConfigParam
import com.chuckiefan.somnipap.store.api.sdk.SomniPapStore
import picocli.CommandLine.Command
import picocli.CommandLine.Model.CommandSpec
import picocli.CommandLine.Option
import picocli.CommandLine.Spec
import java.nio.file.Path

/** somnipap doctor:数据库完整性、未识别标签与卡上各类型数据的日期范围 */
@Command(
    mixinStandardHelpOptions = true,
    name = "doctor",
    description = ["体检:数据库概况与完整性、未识别标签报告、卡上各类型数据的日期范围"],
)
class DoctorCommand : Runnable {
    @Spec
    lateinit var spec: CommandSpec

    @Option(names = ["--card"], description = ["SD 卡根目录(给出时附卡侧数据日期范围报告)"])
    var card: Path? = null

    @Option(names = ["--db"], description = ["数据库文件路径(覆盖配置)"])
    var db: Path? = null

    override fun run() {
        val config = LoadConfigAction().load()
        reportDatabase(config)
        cardPath(config)?.let { cardRoot -> reportCard(cardRoot) }
    }

    /* 数据库侧:概况与未识别标签 */
    private fun reportDatabase(config: AppConfigParam) {
        val store = SomniPapStore(db ?: config.dbPath)
        integrityLines(store.integrityIssues()).forEach { line -> spec.commandLine().out.println(line) }
        val overview = store.query().deviceOverview()
        if (overview == null) {
            spec.commandLine().out.println("数据库:暂无数据")
            return
        }
        spec.commandLine().out.println(
            "数据库:设备 ${overview.serialNumber},${overview.sessionCount} 夜(${overview.firstSessionDate} ~ ${overview.lastSessionDate})",
        )
        val labels = store.unknownLabelsByDate()
        if (labels.isEmpty()) {
            spec.commandLine().out.println("未识别标签:无")
            return
        }
        spec.commandLine().out.println("未识别标签 ${labels.values.sumOf { it.size }} 个:")
        labels.forEach { (date, list) ->
            list.forEach { label ->
                spec.commandLine().out.println("  $date  ${label.kind.name.lowercase()} \"${label.label}\"(${label.sourceFile})")
            }
        }
    }

    /* 完整性行:通过,或列出发现的问题 */
    private fun integrityLines(issues: List<String>): List<String> = if (issues.isEmpty()) {
        listOf("数据库完整性:通过")
    } else {
        listOf("数据库完整性:发现 ${issues.size} 处问题(最多列出 20 处)") + issues.map { "  $it" }
    }

    /* 卡侧:各类型数据的日期范围 */
    private fun reportCard(cardRoot: Path) {
        DoctorCardAction().render(cardRoot).forEach { line -> spec.commandLine().out.println(line) }
    }

    /* 卡目录:命令行优先,其次配置默认卡 */
    private fun cardPath(config: AppConfigParam): Path? = card ?: config.defaultCard
}
