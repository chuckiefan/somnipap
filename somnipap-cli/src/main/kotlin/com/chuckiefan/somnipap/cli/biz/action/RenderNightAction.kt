package com.chuckiefan.somnipap.cli.biz.action

import com.chuckiefan.somnipap.core.query.SessionDetail
import com.chuckiefan.somnipap.core.summary.SessionSummary
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.summary.TherapySettings

/** 单夜详情渲染(纯函数,便于测试) */
class RenderNightAction {
    fun render(detail: SessionDetail): List<String> {
        val lines = ArrayList<String>()
        lines += "治疗夜 ${detail.sessionDate}(UTC${detail.utcOffset ?: "?"})"
        lines += timeLine(detail)
        summaryLines(detail.summary).forEach { lines += it }
        settingsLines(detail.settings).forEach { lines += it }
        lines += "数据概况:文件 ${detail.fileCount} 个,未识别标签 ${detail.unknownLabelCount} 个"
        return lines
    }

    /* 汇总指标读取器(映射表,与渲染顺序解耦) */
    private val readers: Map<SummaryMetric, (SessionSummary) -> Double?> =
        mapOf(
            SummaryMetric.AHI to { it.ahi },
            SummaryMetric.AI to { it.ai },
            SummaryMetric.HI to { it.hi },
            SummaryMetric.LEAK_MEDIAN to { it.leakMedian },
            SummaryMetric.LEAK_95P to { it.leak95p },
            SummaryMetric.LEAK_MAX to { it.leakMax },
            SummaryMetric.PRESSURE_MEDIAN to { it.pressureMedian },
            SummaryMetric.PRESSURE_95P to { it.pressure95p },
            SummaryMetric.PRESSURE_MAX to { it.pressureMax },
            SummaryMetric.TIDAL_VOLUME_MEDIAN to { it.tidalVolumeMedian },
            SummaryMetric.MINUTE_VENTILATION_MEDIAN to { it.minuteVentilationMedian },
            SummaryMetric.MASK_ON_MINUTES to { it.maskOnMinutes },
        )

    /* 时间跨度行 */
    private fun timeLine(detail: SessionDetail): String {
        val start = detail.startAt?.toString()?.replace('T', ' ') ?: "无数据文件"
        val end = detail.endAt?.toString()?.replace('T', ' ') ?: "-"
        return "数据时间:$start ~ $end"
    }

    /* 汇总指标行(有值才打印) */
    private fun summaryLines(summary: SessionSummary?): List<String> {
        if (summary == null) {
            return listOf("汇总:该夜无 STR 汇总记录")
        }
        val lines = ArrayList<String>()
        lines += "汇总:"
        SummaryMetric.entries.forEach { metric ->
            readers[metric]?.invoke(summary)?.let { value -> lines += "  ${metric.name}  ${format(value)} ${metric.unit}" }
        }
        return lines
    }

    /* 设置行 */
    private fun settingsLines(settings: TherapySettings?): List<String> {
        if (settings == null) {
            return emptyList()
        }
        val lines = ArrayList<String>()
        lines += "治疗设置:"
        settings.mode?.let { lines += "  模式  $it" }
        settings.minPressure?.let { lines += "  压力下限  $it cmH2O" }
        settings.maxPressure?.let { lines += "  压力上限  $it cmH2O" }
        settings.eprType?.let { lines += "  EPR 类型  $it" }
        settings.eprLevel?.let { lines += "  EPR 级别  $it" }
        return lines
    }

    /* 数值格式:整数不带小数点 */
    private fun format(value: Double): String = if (value == value.toLong().toDouble()) {
        value.toLong().toString()
    } else {
        "%.1f".format(value)
    }
}
