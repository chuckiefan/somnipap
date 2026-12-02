package com.chuckiefan.somnipap.cli.biz.action

import com.chuckiefan.somnipap.core.inventory.CardInventory

/** 清单渲染:把全卡解析清单转成 dry-run 的文本行(纯函数,便于测试) */
class RenderInventoryAction {
    fun render(inventory: CardInventory): List<String> {
        val lines = ArrayList<String>()
        lines += headerLine(inventory)
        inventory.sessions.forEach { session ->
            val files = session.files.joinToString("/") { it.kind.name }
            lines +=
                "${session.session.sessionDate}  文件 ${session.files.size}($files)" +
                "  AHI ${session.summary?.ahi ?: "-"}" +
                "  趋势 ${session.trends.size} 通道  事件 ${session.events.size}" +
                "  未识别标签 ${session.unknownLabels.size}"
            session.unknownLabels.forEach { unknown ->
                lines += "    未识别 ${unknown.kind.name.lowercase()} \"${unknown.label}\"(${unknown.sourceFile})"
            }
        }
        inventory.skippedFiles.forEach { skipped ->
            lines += "跳过非数据文件:$skipped"
        }
        return lines
    }

    /* 设备头与夜数总览 */
    private fun headerLine(inventory: CardInventory): String {
        val first = inventory.sessions.firstOrNull()?.session?.sessionDate
        val last = inventory.sessions.lastOrNull()?.session?.sessionDate
        return "设备:${inventory.device.brand} 序列号 ${inventory.device.serialNumber}" +
            ",治疗夜 ${inventory.sessions.size} 夜${rangeText(first, last)}"
    }

    private fun rangeText(
        first: java.time.LocalDate?,
        last: java.time.LocalDate?,
    ): String = if (first != null && last != null) {
        "($first ~ $last)"
    } else {
        ""
    }
}
