package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.resmed.biz.label.S10LabelCatalog
import com.chuckiefan.somnipap.resmed.biz.label.SettingKey
import com.chuckiefan.somnipap.resmed.biz.label.SignalMapping
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** S10 各文件类型信号标签与事件文本的映射目录 */
class S10LabelCatalogTest {
    /** STR 文件内 80 个信号标签,按文件内顺序(下标从 0 起) */
    private val strLabels: List<String> =
        listOf(
            "Date", "MaskOn", "MaskOff", "MaskEvents", "Duration", "OnDuration", "PatientHours", "Mode",
            "S.RampEnable", "S.RampTime", "S.C.StartPress", "S.C.Press", "S.EPR.ClinEnable", "S.EPR.EPREnable",
            "S.EPR.Level", "S.EPR.EPRType", "S.AS.Comfort", "S.AS.StartPress", "S.AS.MaxPress", "S.AS.MinPress",
            "S.SmartStart", "S.PtAccess", "S.ABFilter", "S.Mask", "S.Tube", "S.ClimateControl", "S.HumEnable",
            "S.HumLevel", "S.TempEnable", "S.Temp", "HeatedTube", "Humidifier", "BlowPress.95", "BlowPress.5",
            "Flow.95", "Flow.5", "BlowFlow.50", "AmbHumidity.50", "HumTemp.50", "HTubeTemp.50", "HTubePow.50",
            "HumPow.50", "SpO2.50", "SpO2.95", "SpO2.Max", "SpO2Thresh", "MaskPress.50", "MaskPress.95",
            "MaskPress.Max", "TgtIPAP.50", "TgtIPAP.95", "TgtIPAP.Max", "TgtEPAP.50", "TgtEPAP.95", "TgtEPAP.Max",
            "Leak.50", "Leak.95", "Leak.70", "Leak.Max", "MinVent.50", "MinVent.95", "MinVent.Max", "RespRate.50",
            "RespRate.95", "RespRate.Max", "TidVol.50", "TidVol.95", "TidVol.Max", "AHI", "HI", "AI", "OAI",
            "CAI", "UAI", "CSR", "Fault.Device", "Fault.Alarm", "Fault.Humidifier", "Fault.HeatedTube", "Crc16",
        )

    @Test
    fun `STR 的 80 个标签全部有归宿`() {
        assertThat(strLabels).hasSize(STR_LABEL_TOTAL)
        strLabels.forEachIndexed { index, label ->
            assertThat(S10LabelCatalog.signal(FileKind.STR, label))
                .describedAs("下标 %d 的 %s", index, label)
                .isNotNull()
        }
        val mappings = strLabels.map { label -> S10LabelCatalog.signal(FileKind.STR, label) }
        assertThat(mappings.filterIsInstance<SignalMapping.Summary>()).hasSize(SUMMARY_TOTAL)
        assertThat(mappings.filterIsInstance<SignalMapping.Setting>()).hasSize(SETTING_TOTAL)
        assertThat(mappings.filterIsInstance<SignalMapping.Recognized>()).hasSize(RECOGNIZED_TOTAL)
    }

    @Test
    fun `汇总标签带单位换算`() {
        assertThat(S10LabelCatalog.signal(FileKind.STR, "Leak.50"))
            .isEqualTo(SignalMapping.Summary(SummaryMetric.LEAK_MEDIAN, 60.0))
        assertThat(S10LabelCatalog.signal(FileKind.STR, "TidVol.50"))
            .isEqualTo(SignalMapping.Summary(SummaryMetric.TIDAL_VOLUME_MEDIAN, 1000.0))
        assertThat(S10LabelCatalog.signal(FileKind.STR, "AHI"))
            .isEqualTo(SignalMapping.Summary(SummaryMetric.AHI, 1.0))
        assertThat(S10LabelCatalog.signal(FileKind.STR, "Duration"))
            .isEqualTo(SignalMapping.Summary(SummaryMetric.MASK_ON_MINUTES, 1.0))
    }

    @Test
    fun `治疗设置信号映射到设置项`() {
        assertThat(S10LabelCatalog.signal(FileKind.STR, "Mode")).isEqualTo(SignalMapping.Setting(SettingKey.MODE))
        assertThat(S10LabelCatalog.signal(FileKind.STR, "S.EPR.EPREnable"))
            .isEqualTo(SignalMapping.Setting(SettingKey.EPR_ENABLE))
        assertThat(S10LabelCatalog.signal(FileKind.STR, "S.EPR.Level")).isEqualTo(SignalMapping.Setting(SettingKey.EPR_LEVEL))
        assertThat(S10LabelCatalog.signal(FileKind.STR, "S.EPR.EPRType"))
            .isEqualTo(SignalMapping.Setting(SettingKey.EPR_TYPE))
        assertThat(S10LabelCatalog.signal(FileKind.STR, "S.AS.MinPress"))
            .isEqualTo(SignalMapping.Setting(SettingKey.MIN_PRESSURE))
        assertThat(S10LabelCatalog.signal(FileKind.STR, "S.AS.MaxPress"))
            .isEqualTo(SignalMapping.Setting(SettingKey.MAX_PRESSURE))
    }

    @Test
    fun `PLD 标签映射到趋势通道`() {
        assertThat(S10LabelCatalog.signal(FileKind.PLD, "Leak.2s"))
            .isEqualTo(SignalMapping.Trend(TrendChannel.LEAK, 60.0))
        assertThat(S10LabelCatalog.signal(FileKind.PLD, "TidVol.2s"))
            .isEqualTo(SignalMapping.Trend(TrendChannel.TIDAL_VOLUME, 1000.0))
        assertThat(S10LabelCatalog.signal(FileKind.PLD, "FlowLim.2s"))
            .isEqualTo(SignalMapping.Trend(TrendChannel.FLOW_LIMITATION, 100.0))
        assertThat(S10LabelCatalog.signal(FileKind.PLD, "Press.2s"))
            .isEqualTo(SignalMapping.Trend(TrendChannel.THERAPY_PRESSURE, 1.0))
        assertThat(S10LabelCatalog.signal(FileKind.PLD, "MaskPress.2s"))
            .isEqualTo(SignalMapping.Trend(TrendChannel.MASK_PRESSURE, 1.0))
        assertThat(S10LabelCatalog.signal(FileKind.PLD, "EprPress.2s"))
            .isEqualTo(SignalMapping.Trend(TrendChannel.EPAP, 1.0))
        assertThat(S10LabelCatalog.signal(FileKind.PLD, "Snore.2s"))
            .isEqualTo(SignalMapping.Trend(TrendChannel.SNORE_INDEX, 1.0))
    }

    @Test
    fun `BRP 与 SAD 的标签映射到趋势通道`() {
        assertThat(S10LabelCatalog.signal(FileKind.BRP, "Flow.40ms"))
            .isEqualTo(SignalMapping.Trend(TrendChannel.FLOW, 1.0))
        assertThat(S10LabelCatalog.signal(FileKind.BRP, "Press.40ms"))
            .isEqualTo(SignalMapping.Trend(TrendChannel.THERAPY_PRESSURE, 1.0))
        assertThat(S10LabelCatalog.signal(FileKind.SAD, "Pulse.1s"))
            .isEqualTo(SignalMapping.Trend(TrendChannel.PULSE, 1.0))
        assertThat(S10LabelCatalog.signal(FileKind.SAD, "SpO2.1s"))
            .isEqualTo(SignalMapping.Trend(TrendChannel.SPO2, 1.0))
    }

    @Test
    fun `校验信号认识但暂不入库`() {
        assertThat(S10LabelCatalog.signal(FileKind.STR, "Crc16")).isSameAs(SignalMapping.Recognized)
        assertThat(S10LabelCatalog.signal(FileKind.PLD, "Crc16")).isSameAs(SignalMapping.Recognized)
        assertThat(S10LabelCatalog.signal(FileKind.BRP, "Crc16")).isSameAs(SignalMapping.Recognized)
        assertThat(S10LabelCatalog.signal(FileKind.SAD, "Crc16")).isSameAs(SignalMapping.Recognized)
    }

    @Test
    fun `标签按文件类型区分`() {
        assertThat(S10LabelCatalog.signal(FileKind.STR, "Leak.2s")).isNull()
        assertThat(S10LabelCatalog.signal(FileKind.PLD, "Leak.50")).isNull()
    }

    @Test
    fun `未收录的标签返回 null`() {
        assertThat(S10LabelCatalog.signal(FileKind.PLD, "Pressure")).isNull()
    }

    @Test
    fun `事件标注文本映射到事件类型`() {
        assertThat(S10LabelCatalog.eventType("Obstructive Apnea")).isEqualTo(RespiratoryEventType.OBSTRUCTIVE_APNEA)
        assertThat(S10LabelCatalog.eventType("Central Apnea")).isEqualTo(RespiratoryEventType.CENTRAL_APNEA)
        assertThat(S10LabelCatalog.eventType("Hypopnea")).isEqualTo(RespiratoryEventType.HYPOPNEA)
        assertThat(S10LabelCatalog.eventType("Apnea")).isEqualTo(RespiratoryEventType.UNCLASSIFIED_APNEA)
        assertThat(S10LabelCatalog.RECORDING_STARTS).isEqualTo("Recording starts")
        assertThat(S10LabelCatalog.eventType(S10LabelCatalog.RECORDING_STARTS)).isNull()
        assertThat(S10LabelCatalog.eventType("Cheyne-Stokes")).isNull()
    }

    companion object {
        /** STR 文件实测信号标签总数 */
        private const val STR_LABEL_TOTAL = 80

        /** 其中入汇总指标的标签数 */
        private const val SUMMARY_TOTAL = 12

        /** 其中入治疗设置的标签数 */
        private const val SETTING_TOTAL = 6

        /** 其中认识但暂不入库的标签数 */
        private const val RECOGNIZED_TOTAL = 62
    }
}
