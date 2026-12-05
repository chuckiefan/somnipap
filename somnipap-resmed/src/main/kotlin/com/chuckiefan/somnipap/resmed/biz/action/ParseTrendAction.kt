package com.chuckiefan.somnipap.resmed.biz.action

import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.core.trend.TrendSeries
import com.chuckiefan.somnipap.edf.api.model.EdfSignal
import com.chuckiefan.somnipap.resmed.biz.bo.TrendResultBo
import com.chuckiefan.somnipap.resmed.biz.label.S10LabelCatalog
import com.chuckiefan.somnipap.resmed.biz.label.SignalMapping
import com.chuckiefan.somnipap.resmed.biz.param.ParseInputParam

/**
 * 趋势文件(PLD/BRP/SAD)解析:信号按 [S10LabelCatalog] 对应类型的分表映射为
 * 标准通道,采样间隔按"单记录时长 ÷ 单记录采样数"从文件头推算,样本 × scale
 * 换算到模型单位;未收录标签全部报告,Recognized 标签跳过。
 * 零记录文件(空段)不产生序列与未识别。
 */
class ParseTrendAction {
    fun parse(input: ParseInputParam): TrendResultBo {
        if (input.reader.header.recordCount == 0L) {
            return TrendResultBo(emptyList(), emptyList())
        }
        val trends = input.reader.signals.mapNotNull { signal -> trendOf(input, signal) }
        return TrendResultBo(trends, unknownLabelsOf(input))
    }

    /* 单信号的趋势序列(按文件内信号顺序);非 Trend 归宿的信号返回 null */
    private fun trendOf(input: ParseInputParam, signal: EdfSignal): TrendSeries? {
        val mapping = S10LabelCatalog.signal(input.kind, signal.label)
        if (mapping !is SignalMapping.Trend) {
            return null
        }
        val interval = input.reader.header.recordDurationSeconds / signal.samplesPerRecord
        val samples = input.reader.samples(signal.index).map { it * mapping.scale }.toList()
        return TrendSeries(mapping.channel, input.startedAt, interval, samples, input.relativePath)
    }

    /* 未收录的信号标签 */
    private fun unknownLabelsOf(input: ParseInputParam): List<UnknownLabel> = input.reader.signals
        .filter { S10LabelCatalog.signal(input.kind, it.label) == null }
        .map { UnknownLabel(input.relativePath, UnknownLabelKind.SIGNAL, it.index, it.label) }
}
