package com.chuckiefan.somnipap.resmed.biz.action

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.core.trend.TrendSeries
import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import com.chuckiefan.somnipap.resmed.biz.DatalogFileName
import com.chuckiefan.somnipap.resmed.biz.label.S10LabelCatalog
import com.chuckiefan.somnipap.resmed.biz.label.SignalMapping
import java.nio.file.Path

/**
 * 按需读取一个趋势序列的样本:打开序列的来源文件,按文件名解析出的类型查
 * [S10LabelCatalog] 的分表,找到第一个映射到序列通道的信号,逐样本乘 scale
 * 换算成模型单位;越出量程读出 NaN 的缺失样本以 null 占位,样本位置不变;
 * 文件名不合式或没有映射到该通道的信号时读出空列表。
 */
class ReadSamplesAction {
    /** 读取序列样本;来源文件打不开时 EdfReadException 原样抛出 */
    fun read(cardRoot: Path, series: TrendSeries): List<Double?> {
        EdfFileReader.open(cardRoot.resolve(series.sourcePath)).use { reader ->
            return samplesOf(reader, series.channel, kindOf(series.sourcePath))
        }
    }

    /* 通道的样本序列;类型未解析或通道信号不存在时读出空列表 */
    private fun samplesOf(reader: EdfFileReader, channel: TrendChannel, kind: FileKind?): List<Double?> {
        if (kind == null) {
            return emptyList()
        }
        val located = locate(reader, kind, channel) ?: return emptyList()
        return reader.samples(located.index).map { value -> scaled(value, located.scale) }.toList()
    }

    /* 第一个映射到通道的信号与其换算系数;没有时返回 null */
    private fun locate(reader: EdfFileReader, kind: FileKind, channel: TrendChannel): LocatedSignal? {
        reader.signals.forEach { signal ->
            val mapping = S10LabelCatalog.signal(kind, signal.label)
            if (mapping is SignalMapping.Trend && mapping.channel == channel) {
                return LocatedSignal(signal.index, mapping.scale)
            }
        }
        return null
    }

    /* 缺失样本(NaN)占位为 null,其余样本乘 scale 换算成模型单位 */
    private fun scaled(value: Double, scale: Double): Double? = if (value.isNaN()) null else value * scale

    /* 来源文件名解析出的文件类型 */
    private fun kindOf(sourcePath: String): FileKind? = DatalogFileName.parse(sourcePath.substringAfterLast('/'))?.kind

    /* 已定位的通道信号:数据信号序号与单位换算系数 */
    private data class LocatedSignal(val index: Int, val scale: Double)
}
