package com.chuckiefan.somnipap.store.biz.factory

import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.query.SessionListItem
import com.chuckiefan.somnipap.core.summary.SessionSummary
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.summary.TherapySettings
import com.chuckiefan.somnipap.store.biz.JsonText
import com.chuckiefan.somnipap.store.biz.domain.SessionDomain
import com.chuckiefan.somnipap.store.biz.domain.SettingDomain
import com.chuckiefan.somnipap.store.biz.domain.SummaryDomain
import com.chuckiefan.somnipap.store.biz.domain.UnknownLabelDomain
import com.chuckiefan.somnipap.store.biz.param.LabelSourceParam
import java.time.LocalDateTime

/** core 模型到存储领域 bean 的转换(导入管道内部共用) */
object DomainFactory {
    /** 汇总行:12 项指标 + raw_json 兜底(全部指标的原值清单) */
    fun summaryDomain(sessionId: Long, summary: SessionSummary?): SummaryDomain? {
        if (summary == null) {
            return null
        }
        return SummaryDomain(
            sessionId = sessionId,
            ahi = summary.ahi,
            ai = summary.ai,
            hi = summary.hi,
            leakMedian = summary.leakMedian,
            leak95p = summary.leak95p,
            leakMax = summary.leakMax,
            pressureMedian = summary.pressureMedian,
            pressure95p = summary.pressure95p,
            pressureMax = summary.pressureMax,
            tidalVolumeMedian = summary.tidalVolumeMedian,
            minuteVentilationMedian = summary.minuteVentilationMedian,
            maskOnMinutes = summary.maskOnMinutes,
            rawJson = summaryJson(summary),
        )
    }

    /** 设置行(raw_json 兜底) */
    fun settingDomain(sessionId: Long, settings: TherapySettings?): SettingDomain? {
        if (settings == null) {
            return null
        }
        return SettingDomain(
            sessionId = sessionId,
            mode = settings.mode,
            minPressure = settings.minPressure,
            maxPressure = settings.maxPressure,
            eprType = settings.eprType,
            eprLevel = settings.eprLevel,
            rawJson =
            JsonText.obj(
                "mode" to settings.mode,
                "min_pressure" to settings.minPressure,
                "max_pressure" to settings.maxPressure,
                "epr_type" to settings.eprType,
                "epr_level" to settings.eprLevel,
            ),
        )
    }

    /** 未识别标签行(事件文本无信号序号,按 -1 落库) */
    fun labelDomains(source: LabelSourceParam, labels: List<UnknownLabel>): List<UnknownLabelDomain> = labels.map { label ->
        UnknownLabelDomain(
            sessionId = source.sessionId,
            sourcePath = source.sourcePath,
            kind = label.kind,
            signalIndex = label.signalIndex ?: -1,
            label = label.label,
            firstSeenAt = source.seenAt,
        )
    }

    /** 夜列表行:时长取戴面罩时长,缺汇总时回退夜行值 */
    fun sessionListItem(session: SessionDomain, summary: SummaryDomain?): SessionListItem = SessionListItem(
        sessionDate = session.sessionDate,
        durationMinutes = summary?.maskOnMinutes ?: session.durationMinutes,
        ahi = summary?.ahi,
        leak95p = summary?.leak95p,
        pressureMedian = summary?.pressureMedian,
    )

    /** 汇总行转 core 模型(查询侧反向转换);null 原样返回 */
    fun sessionSummary(domain: SummaryDomain?): SessionSummary? {
        if (domain == null) {
            return null
        }
        return SessionSummary(
            ahi = domain.ahi,
            ai = domain.ai,
            hi = domain.hi,
            leakMedian = domain.leakMedian,
            leak95p = domain.leak95p,
            leakMax = domain.leakMax,
            pressureMedian = domain.pressureMedian,
            pressure95p = domain.pressure95p,
            pressureMax = domain.pressureMax,
            tidalVolumeMedian = domain.tidalVolumeMedian,
            minuteVentilationMedian = domain.minuteVentilationMedian,
            maskOnMinutes = domain.maskOnMinutes,
        )
    }

    /** 设置行转 core 模型;null 原样返回 */
    fun therapySettings(domain: SettingDomain?): TherapySettings? {
        if (domain == null) {
            return null
        }
        return TherapySettings(
            mode = domain.mode,
            minPressure = domain.minPressure,
            maxPressure = domain.maxPressure,
            eprType = domain.eprType,
            eprLevel = domain.eprLevel,
        )
    }

    /* 指标读取器:汇总行的取值入口(映射表,避免超复杂分支) */
    private val metricReaders: Map<SummaryMetric, (SessionSummary) -> Double?> =
        mapOf(
            SummaryMetric.AHI to { it.ahi },
            SummaryMetric.AI to { it.ai },
            SummaryMetric.HI to { it.hi },
            SummaryMetric.LEAK_MEDIAN to { it.leakMedian },
            SummaryMetric.LEAK_95P to { it.leak95p },
            SummaryMetric.LEAK_MAX to { it.leakMax },
            SummaryMetric.PRESSURE_MEDIAN to { it.pressureMedian },
            SummaryMetric.PRESSURE_95P to { it.pressure95p },
            SummaryMetric.PRESSURE_MAX to { it.pressureMax },
            SummaryMetric.TIDAL_VOLUME_MEDIAN to { it.tidalVolumeMedian },
            SummaryMetric.MINUTE_VENTILATION_MEDIAN to { it.minuteVentilationMedian },
            SummaryMetric.MASK_ON_MINUTES to { it.maskOnMinutes },
        )

    /** 汇总在指定指标上的值(缺失为 null;指纹摘要与行装配共用) */
    fun metricValue(summary: SessionSummary, metric: SummaryMetric): Double? = metricReaders[metric]?.invoke(summary)

    /* raw_json:全部指标按枚举顺序的原值清单 */
    private fun summaryJson(summary: SessionSummary): String = JsonText.obj(
        SummaryMetric.entries.map { metric -> metric.name to metricValue(summary, metric) },
    )
}
