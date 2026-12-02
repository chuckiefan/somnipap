package com.chuckiefan.somnipap.resmed.biz.action

import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import com.chuckiefan.somnipap.resmed.biz.NoonSplit
import com.chuckiefan.somnipap.resmed.biz.bo.DailySummaryBo
import com.chuckiefan.somnipap.resmed.biz.label.SignalLabelCatalog
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * STR 每日汇总解析:每条数据记录携带一个治疗日的汇总信号值,
 * 记录日期按正午切分从文件起始时刻与记录时长推算。
 *
 * STR 文件内部信号结构以真实样本实测为准,当前按目录映射装配;
 * 未收录标签全部报告,其数值不进入指标。
 */
class ParseStrAction {
    fun parse(
        reader: EdfFileReader,
        relativePath: String,
    ): List<DailySummaryBo> {
        val start = startDateTime(reader)
        val recordDurationSeconds = reader.header.recordDurationSeconds
        val labelMap = labelMap(reader)
        return (0L until reader.header.recordCount).map { r ->
            val recordStart = start.plusSeconds((r * recordDurationSeconds).toLong())
            DailySummaryBo(
                sessionDate = NoonSplit.sessionDateOf(recordStart),
                recordStartedAt = recordStart,
                metrics = metricsOf(labelMap, reader, r),
                unknownLabels = labelMap.filterValues { it == null }.keys.map { index ->
                    UnknownLabel(relativePath, UnknownLabelKind.SIGNAL, index, reader.signals[index].label)
                },
            )
        }
    }

    /* 文件起始时刻(EDF 头不带时区,保持设备本地时间) */
    private fun startDateTime(reader: EdfFileReader): LocalDateTime = LocalDateTime.of(
        reader.header.startAt.year,
        reader.header.startAt.month,
        reader.header.startAt.day,
        reader.header.startAt.hour,
        reader.header.startAt.minute,
        reader.header.startAt.second,
    )

    /* 信号序号 → 汇总指标;未收录标签映射为 null */
    private fun labelMap(reader: EdfFileReader): Map<Int, SummaryMetric?> = reader.signals.associate { signal ->
        signal.index to SignalLabelCatalog.summaryMetrics(signal.label).firstOrNull()
    }

    /* 记录 r 的指标值:物理值原样入表;未收录标签的样本不进入 */
    private fun metricsOf(
        labelMap: Map<Int, SummaryMetric?>,
        reader: EdfFileReader,
        recordIndex: Long,
    ): Map<SummaryMetric, Double> {
        val metrics = LinkedHashMap<SummaryMetric, Double>()
        labelMap.forEach { (index, metric) ->
            if (metric != null) {
                metrics[metric] = reader.readRecord(index, recordIndex)[0]
            }
        }
        return metrics
    }
}
