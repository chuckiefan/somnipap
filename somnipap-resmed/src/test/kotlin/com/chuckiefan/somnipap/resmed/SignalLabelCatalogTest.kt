package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.resmed.biz.label.SignalLabelCatalog
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** 信号标签与事件文本到标准通道/事件类型的映射 */
class SignalLabelCatalogTest {
    @Test
    fun `中文信号标签映射到标准通道`() {
        assertThat(SignalLabelCatalog.trendChannels("漏气")).containsExactly(TrendChannel.LEAK)
        assertThat(SignalLabelCatalog.trendChannels("潮气量")).containsExactly(TrendChannel.TIDAL_VOLUME)
        assertThat(SignalLabelCatalog.trendChannels("呼吸率")).containsExactly(TrendChannel.RESPIRATORY_RATE)
        assertThat(SignalLabelCatalog.trendChannels("面罩压力")).containsExactly(TrendChannel.MASK_PRESSURE)
    }

    @Test
    fun `通用英文信号标签映射到标准通道`() {
        assertThat(SignalLabelCatalog.trendChannels("Leak")).containsExactly(TrendChannel.LEAK)
        assertThat(SignalLabelCatalog.trendChannels("Tidal Volume")).containsExactly(TrendChannel.TIDAL_VOLUME)
        assertThat(SignalLabelCatalog.trendChannels("Resp Rate")).containsExactly(TrendChannel.RESPIRATORY_RATE)
        assertThat(SignalLabelCatalog.trendChannels("Mask Pressure")).containsExactly(TrendChannel.MASK_PRESSURE)
    }

    @Test
    fun `压力缩写标签映射到各自通道`() {
        assertThat(SignalLabelCatalog.trendChannels("吸气压")).containsExactly(TrendChannel.IPAP)
        assertThat(SignalLabelCatalog.trendChannels("呼气压")).containsExactly(TrendChannel.EPAP)
        assertThat(SignalLabelCatalog.trendChannels("IPAP")).containsExactly(TrendChannel.IPAP)
        assertThat(SignalLabelCatalog.trendChannels("EPAP")).containsExactly(TrendChannel.EPAP)
    }

    @Test
    fun `同名压力标签给出按出现顺序的候选通道`() {
        assertThat(SignalLabelCatalog.trendChannels("压力"))
            .containsExactly(TrendChannel.THERAPY_PRESSURE, TrendChannel.MASK_PRESSURE)
        assertThat(SignalLabelCatalog.trendChannels("Pressure"))
            .containsExactly(TrendChannel.THERAPY_PRESSURE, TrendChannel.MASK_PRESSURE)
    }

    @Test
    fun `未收录的信号标签返回空表`() {
        assertThat(SignalLabelCatalog.trendChannels("神秘信号")).isEmpty()
    }

    @Test
    fun `事件标注文本映射到事件类型`() {
        assertThat(SignalLabelCatalog.eventType("阻塞性呼吸暂停")).isEqualTo(RespiratoryEventType.OBSTRUCTIVE_APNEA)
        assertThat(SignalLabelCatalog.eventType("中枢型呼吸暂停")).isEqualTo(RespiratoryEventType.CENTRAL_APNEA)
        assertThat(SignalLabelCatalog.eventType("低通气")).isEqualTo(RespiratoryEventType.HYPOPNEA)
        assertThat(SignalLabelCatalog.eventType("陈-施呼吸周期")).isEqualTo(RespiratoryEventType.CHEYNE_STOKES)
    }

    @Test
    fun `通用英文事件术语映射到事件类型`() {
        assertThat(SignalLabelCatalog.eventType("Obstructive Apnea")).isEqualTo(RespiratoryEventType.OBSTRUCTIVE_APNEA)
        assertThat(SignalLabelCatalog.eventType("Hypopnea")).isEqualTo(RespiratoryEventType.HYPOPNEA)
    }

    @Test
    fun `未收录的事件文本返回 null`() {
        assertThat(SignalLabelCatalog.eventType("未知标注")).isNull()
    }

    @Test
    fun `汇总信号标签映射到汇总指标`() {
        assertThat(SignalLabelCatalog.summaryMetrics("呼吸暂停低通气指数")).containsExactly(SummaryMetric.AHI)
        assertThat(SignalLabelCatalog.summaryMetrics("AHI")).containsExactly(SummaryMetric.AHI)
        assertThat(SignalLabelCatalog.summaryMetrics("漏气中位数")).containsExactly(SummaryMetric.LEAK_MEDIAN)
        assertThat(SignalLabelCatalog.summaryMetrics("压力最大值")).containsExactly(SummaryMetric.PRESSURE_MAX)
        assertThat(SignalLabelCatalog.summaryMetrics("使用时长")).containsExactly(SummaryMetric.MASK_ON_MINUTES)
        assertThat(SignalLabelCatalog.summaryMetrics("Leak Median")).containsExactly(SummaryMetric.LEAK_MEDIAN)
        assertThat(SignalLabelCatalog.summaryMetrics("Mask On Minutes")).containsExactly(SummaryMetric.MASK_ON_MINUTES)
    }

    @Test
    fun `未收录的汇总标签返回空表`() {
        assertThat(SignalLabelCatalog.summaryMetrics("神秘指标")).isEmpty()
    }
}
