package com.chuckiefan.somnipap.resmed.biz.label

/**
 * 治疗设置代码到设备界面名称的对照;只收录经项目方用自有数据确认的条目。
 * 实测卡上有使用的治疗日里,两个代码都是 1;其余代码的含义未确认,查不到时调用方按空处理。
 */
object SettingCodes {
    /** STR 的 Mode 信号:代码 → 治疗模式名称 */
    val MODE_NAMES: Map<Int, String> = mapOf(1 to "全自动正压通气")

    /** STR 的 S.EPR.EPRType 信号:代码 → EPR 类型名称 */
    val EPR_TYPE_NAMES: Map<Int, String> = mapOf(1 to "全部时间")
}
