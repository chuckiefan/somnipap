package com.chuckiefan.somnipap.edf.biz.bo

/** 参与样本读取的数据信号:子头取值与其样本在单条数据记录内的字节偏移 */
data class EdfDataSignalBo(val subheader: EdfRawSignalBo, val byteOffset: Int)
