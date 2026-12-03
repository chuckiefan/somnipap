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

/** 跨夜统计:区间内逐夜序列与所选指标的均值/中位数(单遍扫夜拼装) */
class PeriodStatsAction {
    /** 统计区间数据;无设备时返回空统计 */
    fun statistics(conn: Connection, param: PeriodQueryParam): PeriodStatistics {
        val device = DeviceService().findLatest(conn) ?: return emptyStats(param)
        val sessions = SessionService().listByRange(conn, SessionRangeParam(device.id, param.from, param.to, MAX_NIGHTS))
        val summaries = SummaryService()
        val collected = param.metrics.associateWith { ArrayList<Double>() }
        val nights =
            sessions.map { session ->
                val raw = session.id?.let { summaries.findBySession(conn, it) }
                val summary = DomainFactory.sessionSummary(raw)
                summary?.let { loaded ->
                    param.metrics.forEach { metric ->
                        DomainFactory.metricValue(loaded, metric)?.let { value -> collected.getValue(metric).add(value) }
                    }
                }
                DomainFactory.sessionListItem(session, raw)
            }
        return PeriodStatistics(param.from, param.to, nights, collected.mapValues { statisticsOf(it.value) })
    }

    /* 空统计 */
    private fun emptyStats(param: PeriodQueryParam): PeriodStatistics = PeriodStatistics(param.from, param.to, emptyList(), emptyMap())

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
