package com.chuckiefan.somnipap.edf.api.sdk

import com.chuckiefan.somnipap.edf.api.factory.EdfModelFactory
import com.chuckiefan.somnipap.edf.api.model.EdfAnnotation
import com.chuckiefan.somnipap.edf.api.model.EdfHeader
import com.chuckiefan.somnipap.edf.api.model.EdfSignal
import com.chuckiefan.somnipap.edf.biz.EdfSampleValue
import com.chuckiefan.somnipap.edf.biz.bo.EdfFileBo
import com.chuckiefan.somnipap.edf.biz.manager.EdfFileParseManager
import com.chuckiefan.somnipap.edf.biz.wrapper.EdfFileWrapper
import java.nio.file.Path

/**
 * EDF/EDF+ 文件只读门面。打开时把整个文件读入内存并完成头部、信号与标注的装配,
 * 对外只暴露本模块的不可变数据对象。样本的数字值越出量程时读出 NaN,表示缺失。
 *
 * [signals] 只含数据信号(与样本读取的信号序号一一对应);EDF+ 标注通道
 * 不进入信号清单,标注统一经 [annotations] 读取。样本读取按需定位,
 * 多信号交错读取、同一记录重复读取互不干扰。
 */
class EdfFileReader private constructor(
    private val file: EdfFileBo,
    val header: EdfHeader,
    val signals: List<EdfSignal>,
    val annotations: List<EdfAnnotation>,
) : AutoCloseable {
    private var closed = false

    /** 读取数据信号的整条记录样本(物理值),长度等于该信号的单记录采样数 */
    fun readRecord(signalIndex: Int, recordIndex: Long): DoubleArray {
        check(!closed) { "reader 已关闭" }
        val signal = signal(signalIndex)
        require(recordIndex in 0 until header.recordCount) {
            "recordIndex 越界: $recordIndex,有效范围 [0, ${header.recordCount})"
        }
        val start = recordIndex * signal.samplesPerRecord
        return DoubleArray(signal.samplesPerRecord) { EdfSampleValue.at(file, signalIndex, start + it) }
    }

    /** 读取数据信号从 offset 起 count 个样本(物理值) */
    fun readSamples(signalIndex: Int, offset: Long, count: Int): DoubleArray {
        check(!closed) { "reader 已关闭" }
        val signal = signal(signalIndex)
        require(count >= 0) { "count 不能为负: $count" }
        if (count == 0) {
            return DoubleArray(0)
        }
        require(offset in 0 until signal.totalSamples) {
            "offset 越界: $offset,有效范围 [0, ${signal.totalSamples})"
        }
        require(offset + count <= signal.totalSamples) {
            "读取区间 [$offset, ${offset + count}) 超出信号总采样数 ${signal.totalSamples}"
        }
        return DoubleArray(count) { EdfSampleValue.at(file, signalIndex, offset + it) }
    }

    /**
     * 数据信号全部样本的惰性序列(逐样本读取,物理值)。
     * 每次消费序列都重新读取,可多次消费。
     */
    fun samples(signalIndex: Int): Sequence<Double> = sequence {
        check(!closed) { "reader 已关闭" }
        val signal = signal(signalIndex)
        yieldAll((0 until signal.totalSamples).asSequence().map { EdfSampleValue.at(file, signalIndex, it) })
    }

    override fun close() {
        closed = true
    }

    private fun signal(signalIndex: Int): EdfSignal {
        require(signalIndex in signals.indices) {
            "signalIndex 越界: $signalIndex,有效范围 [0, ${signals.size})"
        }
        return signals[signalIndex]
    }

    companion object {
        /** 打开 EDF/EDF+ 文件;文件不存在、读取失败或格式错误时抛出 EdfReadException */
        fun open(path: Path): EdfFileReader {
            val parsed = EdfFileParseManager().parse(EdfFileWrapper().readAllBytes(path))
            val factory = EdfModelFactory()
            return EdfFileReader(parsed.file, factory.header(parsed), factory.signals(parsed), factory.annotations(parsed))
        }
    }
}
