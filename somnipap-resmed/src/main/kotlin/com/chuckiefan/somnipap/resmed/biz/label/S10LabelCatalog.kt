package com.chuckiefan.somnipap.resmed.biz.label

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.trend.TrendChannel

/**
 * S10 各文件类型信号标签的映射目录。标签清单按自有序列号脱敏样本实测逐字登记
 * (与格式事实底册的记录一致),取代按界面语言猜测标签的旧目录,旧的
 * SignalLabelCatalog 待装配层切换后删除。
 *
 * STR 文件的 80 个信号标签里,12 个入汇总指标、6 个入治疗设置、其余 62 个
 * 认识但暂不入库;PLD/BRP/SAD 各收录实测趋势信号,Crc16 一律认识暂不入库;
 * EVE 与 CSL 是标注文件,不查信号标签。
 */
object S10LabelCatalog {
    /** 每个标注文件的第一条正文标注,不是事件 */
    const val RECORDING_STARTS = "Recording starts"

    /* EDF 层物理值即模型单位,无需换算 */
    private const val SCALE_IDENTITY = 1.0

    /* 漏气从升/秒换算到升/分 */
    private const val SCALE_LEAK = 60.0

    /* 容积从升换算到毫升 */
    private const val SCALE_VOLUME = 1000.0

    /* 流量受限从占比换算到百分比 */
    private const val SCALE_PERCENT = 100.0

    /** STR 的 80 个信号标签 → 归宿(按文件内顺序登记) */
    private val strSignals: Map<String, SignalMapping> =
        mapOf(
            /* 时间与使用 */
            "Date" to SignalMapping.Recognized,
            "MaskOn" to SignalMapping.Recognized,
            "MaskOff" to SignalMapping.Recognized,
            "MaskEvents" to SignalMapping.Recognized,
            "Duration" to SignalMapping.Summary(SummaryMetric.MASK_ON_MINUTES, SCALE_IDENTITY),
            "OnDuration" to SignalMapping.Recognized,
            "PatientHours" to SignalMapping.Recognized,
            /* 治疗设置 */
            "Mode" to SignalMapping.Setting(SettingKey.MODE),
            "S.RampEnable" to SignalMapping.Recognized,
            "S.RampTime" to SignalMapping.Recognized,
            "S.C.StartPress" to SignalMapping.Recognized,
            "S.C.Press" to SignalMapping.Recognized,
            "S.EPR.ClinEnable" to SignalMapping.Recognized,
            "S.EPR.EPREnable" to SignalMapping.Setting(SettingKey.EPR_ENABLE),
            "S.EPR.Level" to SignalMapping.Setting(SettingKey.EPR_LEVEL),
            "S.EPR.EPRType" to SignalMapping.Setting(SettingKey.EPR_TYPE),
            "S.AS.Comfort" to SignalMapping.Recognized,
            "S.AS.StartPress" to SignalMapping.Recognized,
            "S.AS.MaxPress" to SignalMapping.Setting(SettingKey.MAX_PRESSURE),
            "S.AS.MinPress" to SignalMapping.Setting(SettingKey.MIN_PRESSURE),
            "S.SmartStart" to SignalMapping.Recognized,
            "S.PtAccess" to SignalMapping.Recognized,
            "S.ABFilter" to SignalMapping.Recognized,
            "S.Mask" to SignalMapping.Recognized,
            "S.Tube" to SignalMapping.Recognized,
            "S.ClimateControl" to SignalMapping.Recognized,
            "S.HumEnable" to SignalMapping.Recognized,
            "S.HumLevel" to SignalMapping.Recognized,
            "S.TempEnable" to SignalMapping.Recognized,
            "S.Temp" to SignalMapping.Recognized,
            "HeatedTube" to SignalMapping.Recognized,
            "Humidifier" to SignalMapping.Recognized,
            /* 温湿度与功率统计 */
            "BlowPress.95" to SignalMapping.Recognized,
            "BlowPress.5" to SignalMapping.Recognized,
            "Flow.95" to SignalMapping.Recognized,
            "Flow.5" to SignalMapping.Recognized,
            "BlowFlow.50" to SignalMapping.Recognized,
            "AmbHumidity.50" to SignalMapping.Recognized,
            "HumTemp.50" to SignalMapping.Recognized,
            "HTubeTemp.50" to SignalMapping.Recognized,
            "HTubePow.50" to SignalMapping.Recognized,
            "HumPow.50" to SignalMapping.Recognized,
            "SpO2.50" to SignalMapping.Recognized,
            "SpO2.95" to SignalMapping.Recognized,
            "SpO2.Max" to SignalMapping.Recognized,
            "SpO2Thresh" to SignalMapping.Recognized,
            /* 压力与漏气统计 */
            "MaskPress.50" to SignalMapping.Recognized,
            "MaskPress.95" to SignalMapping.Recognized,
            "MaskPress.Max" to SignalMapping.Recognized,
            "TgtIPAP.50" to SignalMapping.Summary(SummaryMetric.PRESSURE_MEDIAN, SCALE_IDENTITY),
            "TgtIPAP.95" to SignalMapping.Summary(SummaryMetric.PRESSURE_95P, SCALE_IDENTITY),
            "TgtIPAP.Max" to SignalMapping.Summary(SummaryMetric.PRESSURE_MAX, SCALE_IDENTITY),
            "TgtEPAP.50" to SignalMapping.Recognized,
            "TgtEPAP.95" to SignalMapping.Recognized,
            "TgtEPAP.Max" to SignalMapping.Recognized,
            "Leak.50" to SignalMapping.Summary(SummaryMetric.LEAK_MEDIAN, SCALE_LEAK),
            "Leak.95" to SignalMapping.Summary(SummaryMetric.LEAK_95P, SCALE_LEAK),
            "Leak.70" to SignalMapping.Recognized,
            "Leak.Max" to SignalMapping.Summary(SummaryMetric.LEAK_MAX, SCALE_LEAK),
            /* 通气与呼吸统计 */
            "MinVent.50" to SignalMapping.Summary(SummaryMetric.MINUTE_VENTILATION_MEDIAN, SCALE_IDENTITY),
            "MinVent.95" to SignalMapping.Recognized,
            "MinVent.Max" to SignalMapping.Recognized,
            "RespRate.50" to SignalMapping.Recognized,
            "RespRate.95" to SignalMapping.Recognized,
            "RespRate.Max" to SignalMapping.Recognized,
            "TidVol.50" to SignalMapping.Summary(SummaryMetric.TIDAL_VOLUME_MEDIAN, SCALE_VOLUME),
            "TidVol.95" to SignalMapping.Recognized,
            "TidVol.Max" to SignalMapping.Recognized,
            /* 指数 */
            "AHI" to SignalMapping.Summary(SummaryMetric.AHI, SCALE_IDENTITY),
            "HI" to SignalMapping.Summary(SummaryMetric.HI, SCALE_IDENTITY),
            "AI" to SignalMapping.Summary(SummaryMetric.AI, SCALE_IDENTITY),
            "OAI" to SignalMapping.Recognized,
            "CAI" to SignalMapping.Recognized,
            "UAI" to SignalMapping.Recognized,
            "CSR" to SignalMapping.Recognized,
            /* 故障与校验 */
            "Fault.Device" to SignalMapping.Recognized,
            "Fault.Alarm" to SignalMapping.Recognized,
            "Fault.Humidifier" to SignalMapping.Recognized,
            "Fault.HeatedTube" to SignalMapping.Recognized,
            "Crc16" to SignalMapping.Recognized,
        )

    /** PLD 低分辨率趋势的信号标签 → 归宿 */
    private val pldSignals: Map<String, SignalMapping> =
        mapOf(
            "Press.2s" to SignalMapping.Trend(TrendChannel.THERAPY_PRESSURE, SCALE_IDENTITY),
            "MaskPress.2s" to SignalMapping.Trend(TrendChannel.MASK_PRESSURE, SCALE_IDENTITY),
            "EprPress.2s" to SignalMapping.Trend(TrendChannel.EPAP, SCALE_IDENTITY),
            "Leak.2s" to SignalMapping.Trend(TrendChannel.LEAK, SCALE_LEAK),
            "RespRate.2s" to SignalMapping.Trend(TrendChannel.RESPIRATORY_RATE, SCALE_IDENTITY),
            "TidVol.2s" to SignalMapping.Trend(TrendChannel.TIDAL_VOLUME, SCALE_VOLUME),
            "MinVent.2s" to SignalMapping.Trend(TrendChannel.MINUTE_VENTILATION, SCALE_IDENTITY),
            "Snore.2s" to SignalMapping.Trend(TrendChannel.SNORE_INDEX, SCALE_IDENTITY),
            "FlowLim.2s" to SignalMapping.Trend(TrendChannel.FLOW_LIMITATION, SCALE_PERCENT),
            "Crc16" to SignalMapping.Recognized,
        )

    /** BRP 高分辨率波形的信号标签 → 归宿 */
    private val brpSignals: Map<String, SignalMapping> =
        mapOf(
            "Flow.40ms" to SignalMapping.Trend(TrendChannel.FLOW, SCALE_IDENTITY),
            "Press.40ms" to SignalMapping.Trend(TrendChannel.THERAPY_PRESSURE, SCALE_IDENTITY),
            "Crc16" to SignalMapping.Recognized,
        )

    /** SAD 血氧文件的信号标签 → 归宿 */
    private val sadSignals: Map<String, SignalMapping> =
        mapOf(
            "Pulse.1s" to SignalMapping.Trend(TrendChannel.PULSE, SCALE_IDENTITY),
            "SpO2.1s" to SignalMapping.Trend(TrendChannel.SPO2, SCALE_IDENTITY),
            "Crc16" to SignalMapping.Recognized,
        )

    /** 文件类型 → 该类型的信号标签表;EVE 与 CSL 不查信号标签,故不在表内 */
    private val signalsByKind: Map<FileKind, Map<String, SignalMapping>> =
        mapOf(
            FileKind.STR to strSignals,
            FileKind.PLD to pldSignals,
            FileKind.BRP to brpSignals,
            FileKind.SAD to sadSignals,
        )

    /** 事件标注文本 → 事件类型;Recording starts 不是事件,Cheyne-Stokes 暂不收录 */
    private val eventTypes: Map<String, RespiratoryEventType> =
        mapOf(
            "Obstructive Apnea" to RespiratoryEventType.OBSTRUCTIVE_APNEA,
            "Central Apnea" to RespiratoryEventType.CENTRAL_APNEA,
            "Hypopnea" to RespiratoryEventType.HYPOPNEA,
            "Apnea" to RespiratoryEventType.UNCLASSIFIED_APNEA,
        )

    /** 信号标签的归宿;未识别返回 null */
    fun signal(kind: FileKind, label: String): SignalMapping? {
        val table = signalsByKind[kind] ?: return null
        return table[label]
    }

    /** 事件标注文本对应的事件类型;不是事件返回 null */
    fun eventType(text: String): RespiratoryEventType? = eventTypes[text]
}
