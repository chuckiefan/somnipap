package com.chuckiefan.somnipap.cli.api.cli

import com.chuckiefan.somnipap.cli.biz.action.LoadConfigAction
import com.chuckiefan.somnipap.cli.biz.action.RenderImportReportAction
import com.chuckiefan.somnipap.cli.biz.action.RenderInventoryAction
import com.chuckiefan.somnipap.core.spi.DeviceAdapterRegistry
import com.chuckiefan.somnipap.store.api.sdk.SomniPapStore
import com.chuckiefan.somnipap.store.biz.param.ImportParam
import picocli.CommandLine.Command
import picocli.CommandLine.Model.CommandSpec
import picocli.CommandLine.Option
import picocli.CommandLine.Spec
import java.nio.file.Path

/** somnipap import:扫卡、解析、入库;--dry-run 只打印解析清单 */
@Command(
    mixinStandardHelpOptions = true,
    name = "import",
    description = ["扫描呼吸机 SD 卡并导入数据库(--dry-run 只打印每夜解析清单)"],
)
class ImportCommand : Runnable {
    @Spec
    lateinit var spec: CommandSpec

    @Option(names = ["--card"], description = ["SD 卡根目录(缺省取配置 import.default_card)"])
    var card: Path? = null

    @Option(names = ["--dry-run"], description = ["只打印每夜解析清单,不写库"])
    var dryRun: Boolean = false

    @Option(names = ["--full"], description = ["强制全量重扫(源未变的夜也重跑合并)"])
    var full: Boolean = false

    @Option(names = ["--db"], description = ["数据库文件路径(覆盖配置)"])
    var db: Path? = null

    @Option(names = ["--archive"], description = ["归档目录(覆盖配置)"])
    var archive: Path? = null

    override fun run() {
        val config = LoadConfigAction().load()
        val cardPath = card ?: config.defaultCard ?: error("未指定 SD 卡:用 --card 或在配置里设 import.default_card")
        val resolved = DeviceAdapterRegistry.resolve(cardPath) ?: error("未识别的设备卡:$cardPath")
        val inventory = resolved.adapter.readCardInventory(cardPath)
        if (dryRun) {
            RenderInventoryAction().render(inventory).forEach { line -> spec.commandLine().out.println(line) }
            return
        }
        importAndRender(
            ImportParam(cardPath, inventory, archive ?: config.archiveDir, full) { series ->
                resolved.adapter.readSamples(cardPath, series)
            },
            db ?: config.dbPath,
        )
    }

    /* 正式导入:写库并归档,打印逐夜结果 */
    private fun importAndRender(request: ImportParam, dbPath: Path) {
        val report = SomniPapStore(dbPath).import(request)
        RenderImportReportAction().render(report).forEach { line -> spec.commandLine().out.println(line) }
    }
}
