package com.chuckiefan.somnipap.cli.api.cli

import com.chuckiefan.somnipap.cli.biz.action.RenderInventoryAction
import com.chuckiefan.somnipap.core.spi.DeviceAdapterRegistry
import picocli.CommandLine.Command
import picocli.CommandLine.Model.CommandSpec
import picocli.CommandLine.Option
import picocli.CommandLine.Spec
import java.nio.file.Path

/** somnipap import:扫卡、解析、入库;阶段 2 仅支持 --dry-run 解析清单 */
@Command(
    name = "import",
    description = ["扫描呼吸机 SD 卡并导入数据(阶段 2 仅支持 --dry-run)"],
)
class ImportCommand : Runnable {
    @Spec
    lateinit var spec: CommandSpec

    @Option(names = ["--card"], description = ["SD 卡根目录"], required = true)
    lateinit var card: Path

    @Option(names = ["--dry-run"], description = ["只打印每夜解析清单,不写库"])
    var dryRun: Boolean = false

    @Option(names = ["--full"], description = ["强制全量重扫(阶段 3 起生效)"])
    var full: Boolean = false

    override fun run() {
        check(dryRun) { "阶段 2 尚未支持写库,请加 --dry-run 查看解析清单" }
        val resolved =
            DeviceAdapterRegistry.resolve(card)
                ?: error("未识别的设备卡:$card")
        val inventory = resolved.adapter.readCardInventory(card)
        RenderInventoryAction().render(inventory).forEach { line ->
            spec.commandLine().out.println(line)
        }
    }
}
