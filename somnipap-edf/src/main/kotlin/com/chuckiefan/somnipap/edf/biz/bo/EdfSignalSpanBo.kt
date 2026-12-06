package com.chuckiefan.somnipap.edf.biz.bo

/** 标注通道在单条数据记录内的字节区间 */
data class EdfSignalSpanBo(val offset: Int, val length: Int)
