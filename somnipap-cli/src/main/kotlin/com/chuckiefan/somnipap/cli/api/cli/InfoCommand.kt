package com.chuckiefan.somnipap.cli.api.cli

import com.chuckiefan.somnipap.cli.biz.action.LoadConfigAction
import com.chuckiefan.somnipap.core.query.DeviceOverview
import com.chuckiefan.somnipap.store.api.sdk.SomniPapStore
import picocli.CommandLine.Command
import picocli.CommandLine.Model.CommandSpec
import picocli.CommandLine.Option
import picocli.CommandLine.Spec
import java.nio.file.Path

/** somnipap info:设备信息与数据覆盖范围 */
@Command(mixinStandardHelpOptions = true, name = "info", description = ["显示设备信息与数据覆盖范围"])
class InfoCommand : Runnable {
    @Spec
    lateinit var spec: CommandSpec

    @Option(names = ["--db"], description = ["数据库文件路径(覆盖配置)"])
    var db: Path? = null

    override fun run() {
        val store = SomniPapStore(db ?: LoadConfigAction().load().dbPath)
        val overview = store.query().deviceOverview()
        if (overview == null) {
            spec.commandLine().out.println("库中暂无数据:先执行 somnipap import")
            return
        }
        render(overview).forEach { line -> spec.commandLine().out.println(line) }
    }

    /* 概况渲染 */
    private fun render(overview: DeviceOverview): List<String> = listOf(
        "设备:${overview.brand} 序列号 ${overview.serialNumber}",
        modelLine(overview),
        "数据覆盖:${overview.firstSessionDate ?: "-"} ~ ${overview.lastSessionDate ?: "-"},共 ${overview.sessionCount} 夜",
        "最近导入:${overview.lastImportAt ?: "-"}",
    )

    /* 型号与固件行(待 Identification 实测,当前通常缺省) */
    private fun modelLine(overview: DeviceOverview): String = if (overview.model == null && overview.firmware == null) {
        "型号/固件:待 Identification 实测后入库"
    } else {
        "型号/固件:${overview.model ?: "-"} / ${overview.firmware ?: "-"}"
    }
}
