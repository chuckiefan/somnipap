package com.chuckiefan.somnipap.resmed.biz.action

import com.chuckiefan.somnipap.core.summary.SessionSummary
import com.chuckiefan.somnipap.core.summary.SummaryMetric

/** 汇总指标装配:把 STR 信号值表转成会话汇总,缺失的指标为 null */
class AssembleSummaryAction {
    fun assemble(metrics: Map<SummaryMetric, Double>): SessionSummary = SessionSummary(
        ahi = metrics[SummaryMetric.AHI],
        ai = metrics[SummaryMetric.AI],
        hi = metrics[SummaryMetric.HI],
        leakMedian = metrics[SummaryMetric.LEAK_MEDIAN],
        leak95p = metrics[SummaryMetric.LEAK_95P],
        leakMax = metrics[SummaryMetric.LEAK_MAX],
        pressureMedian = metrics[SummaryMetric.PRESSURE_MEDIAN],
        pressure95p = metrics[SummaryMetric.PRESSURE_95P],
        pressureMax = metrics[SummaryMetric.PRESSURE_MAX],
        tidalVolumeMedian = metrics[SummaryMetric.TIDAL_VOLUME_MEDIAN],
        minuteVentilationMedian = metrics[SummaryMetric.MINUTE_VENTILATION_MEDIAN],
        maskOnMinutes = metrics[SummaryMetric.MASK_ON_MINUTES],
    )
}
