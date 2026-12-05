package com.chuckiefan.somnipap.edf.biz

import com.chuckiefan.somnipap.edf.biz.bo.EdfFileBo
import com.chuckiefan.somnipap.edf.biz.bo.EdfRawSignalBo

/**
 * EDF 样本读取(无状态纯函数):按信号序号与样本序号定位 16 位小端整数并换算物理值。
 * 数字值落在 [digitalMin, digitalMax] 之内按量程线性换算,越界读出 NaN,表示缺失。
 */
object EdfSampleValue {
    /** 数据信号 signalIndex 的第 sampleIndex 个样本(都从 0 起;样本序号跨记录连续计数) */
    fun at(file: EdfFileBo, signalIndex: Int, sampleIndex: Long): Double {
        val signal = file.dataSignals[signalIndex]
        val perRecord = signal.subheader.samplesPerRecord
        val record = sampleIndex / perRecord
        val inRecord = (sampleIndex % perRecord).toInt()
        val recordStart = (file.main.headerSize + record * file.recordSize).toInt()
        return physical(rawInt(file.bytes, recordStart + signal.byteOffset + inRecord * BYTES_PER_SAMPLE), signal.subheader)
    }

    /* 16 位小端整数 */
    private fun rawInt(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and LOW_BYTE) or (bytes[offset + 1].toInt() shl BITS_PER_BYTE)

    /* 物理值换算:数字值在量程内按线性换算,越界为 NaN(缺失) */
    private fun physical(raw: Int, signal: EdfRawSignalBo): Double {
        if (raw < signal.digitalMinimum || raw > signal.digitalMaximum) {
            return Double.NaN
        }
        val perDigital = (signal.physicalMaximum - signal.physicalMinimum) / (signal.digitalMaximum - signal.digitalMinimum)
        return signal.physicalMinimum + (raw - signal.digitalMinimum) * perDigital
    }

    /* object 内不能再放 companion object,私有常量直接声明在这里 */
    private const val BYTES_PER_SAMPLE = 2
    private const val BITS_PER_BYTE = 8
    private const val LOW_BYTE = 0xFF
}
