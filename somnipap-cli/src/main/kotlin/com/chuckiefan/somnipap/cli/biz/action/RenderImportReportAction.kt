package com.chuckiefan.somnipap.cli.biz.action

import com.chuckiefan.somnipap.store.biz.bo.ImportAction
import com.chuckiefan.somnipap.store.biz.bo.ImportReportBo

/** 导入报告渲染:总览与逐夜结果(纯函数,便于测试) */
class RenderImportReportAction {
    fun render(report: ImportReportBo): List<String> {
        val lines = ArrayList<String>()
        val imported = report.sessions.count { it.action == ImportAction.IMPORTED }
        val updated = report.sessions.count { it.action == ImportAction.UPDATED }
        val skipped = report.sessions.count { it.action == ImportAction.SKIPPED }
        lines += "设备 ${report.serial}:新夜 $imported,刷新 $updated,跳过 $skipped(共 ${report.sessions.size} 夜)"
        report.sessions.forEach { outcome ->
            val actionLabel =
                when (outcome.action) {
                    ImportAction.IMPORTED -> "新夜"
                    ImportAction.UPDATED -> "刷新"
                    ImportAction.SKIPPED -> "跳过"
                }
            lines +=
                "  ${outcome.sessionDate}  $actionLabel  样本 ${outcome.sampleRows} 行  事件 ${outcome.eventRows} 条  文件 ${outcome.fileCount}"
        }
        return lines
    }
}
