package com.chuckiefan.somnipap.edf.biz.bo

/** 主头里的录制起始时刻(设备本地时间,不带时区) */
data class EdfStartBo(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int, val second: Int)
