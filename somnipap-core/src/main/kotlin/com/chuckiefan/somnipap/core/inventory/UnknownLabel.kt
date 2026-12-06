package com.chuckiefan.somnipap.core.inventory

/** 未识别标签的种类 */
enum class UnknownLabelKind {
    /** EDF 信号子头的标签 */
    SIGNAL,

    /** 事件标注通道里的标注文本 */
    EVENT,
}

/** 未识别的标签:保留原文与位置,由 doctor 命令与导入报告集中呈现 */
data class UnknownLabel(
    /** 所在文件的卡上相对路径 */
    val sourceFile: String,
    val kind: UnknownLabelKind,
    /** 信号标签时为信号在文件中的序号,事件文本时为 null */
    val signalIndex: Int?,
    /** 标签原文(S10 的信号标签与事件文本都是英文,不随设备界面语言本地化) */
    val label: String,
)
