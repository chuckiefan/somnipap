package com.chuckiefan.somnipap.resmed.biz.action

import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.core.trend.TrendSeries
import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import com.chuckiefan.somnipap.resmed.biz.bo.TrendResultBo
import com.chuckiefan.somnipap.resmed.biz.label.SignalLabelCatalog
import java.time.LocalDateTime

/**
 * 趋势文件(PLD/BRP/SAD)解析:信号按标签目录映射为标准通道,
 * 同名双通道按出现顺序取候选;未收录标签全部报告,其样本不进入通道。
 * 采样间隔按"单记录时长 ÷ 单记录采样数"从文件头推算。
 */
class ParseTrendAction {
    fun parse(
        reader: EdfFileReader,
        relativePath: String,
        startedAt: LocalDateTime,
    ): TrendResultBo {
        val occurrences = HashMap<String, Int>()
        val trends = ArrayList<TrendSeries>()
        val unknownLabels = ArrayList<UnknownLabel>()
        reader.signals.forEach { signal ->
            val candidates = SignalLabelCatalog.trendChannels(signal.label)
            val occurrence = occurrences.getOrDefault(signal.label, 0)
            occurrences[signal.label] = occurrence + 1
            val channel = candidates.getOrNull(occurrence)
            if (channel == null) {
                unknownLabels += UnknownLabel(relativePath, UnknownLabelKind.SIGNAL, signal.index, signal.label)
            } else {
                val interval = reader.header.recordDurationSeconds / signal.samplesPerRecord
                trends += TrendSeries(channel, startedAt, interval, reader.samples(signal.index).toList())
            }
        }
        return TrendResultBo(trends, unknownLabels)
    }
}
