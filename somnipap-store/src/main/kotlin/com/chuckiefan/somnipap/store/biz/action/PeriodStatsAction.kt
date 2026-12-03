package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.query.MetricStatistics
import com.chuckiefan.somnipap.core.query.PeriodStatistics
import com.chuckiefan.somnipap.core.query.SessionListItem
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.store.biz.factory.DomainFactory
import com.chuckiefan.somnipap.store.biz.param.PeriodQueryParam
import com.chuckiefan.somnipap.store.biz.param.SessionRangeParam
import com.chuckiefan.somnipap.store.biz.service.DeviceService
import com.chuckiefan.somnipap.store.biz.service.SessionService
import com.chuckiefan.somnipap.store.biz.service.SummaryService
import java.sql.Connection

/** 跨夜统计:区间内逐夜序列与所选指标的均值/中位数 */
class PeriodStatsAction {
    /** 统计区间数据;无设备时返回空统计 */
    fun statistics(conn: Connection, param: PeriodQueryParam): PeriodStatistics {
        val device = DeviceService().findLatest(conn) ?: return emptyStats(param)
        val nights = ListSessionsAction().list(conn, SessionRangeParam(device.id, param.from, param.to, MAX_NIGHTS))
        val values = collectMetricValues(conn, param, device.id)
        return PeriodStatistics(param.from, param.to, nights, values.mapValues { statisticsOf(it.value) })
    }

    /* 空统计 */
    private fun emptyStats(param: PeriodQueryParam): PeriodStatistics = PeriodStatistics(param.from, param.to, emptyList(), emptyMap())

    /* 逐指标收集区间内的原值(按夜汇总行取) */
    private fun collectMetricValues(conn: Connection, param: PeriodQueryParam, deviceId: Long): Map<SummaryMetric, MutableList<Double>> {
        val sessions = SessionService()
        val summaries = SummaryService()
        val collected = param.metrics.associateWith { ArrayList<Double>() }
        val range = SessionRangeParam(deviceId, param.from, param.to, MAX_NIGHTS)
        sessions.listByRange(conn, range).forEach { session ->
            val id = session.id ?: return@forEach
            val summary = DomainFactory.sessionSummary(summaries.findBySession(conn, id)) ?: return@forEach
            param.metrics.forEach { metric ->
                DomainFactory.metricValue(summary, metric)?.let { value -> collected[metric]?.add(value) }
            }
        }
        return collected
    }

    /* 均值与中位数(偶数个取中间两数均值) */
    private fun statisticsOf(values: List<Double>): MetricStatistics {
        if (values.isEmpty()) {
            return MetricStatistics(0, null, null)
        }
        val sorted = values.sorted()
        val middle = sorted.size / 2
        val median =
            if (sorted.size % 2 == 1) {
                sorted[middle]
            } else {
                (sorted[middle - 1] + sorted[middle]) / 2.0
            }
        return MetricStatistics(sorted.size, sorted.average(), median)
    }

    private companion object {
        /* 区间上限:约两年的治疗夜 */
        const val MAX_NIGHTS = 800
    }
}
