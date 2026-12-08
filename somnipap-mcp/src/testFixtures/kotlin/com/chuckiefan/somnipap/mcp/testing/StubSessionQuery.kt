package com.chuckiefan.somnipap.mcp.testing

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.query.DeviceOverview
import com.chuckiefan.somnipap.core.query.EventPage
import com.chuckiefan.somnipap.core.query.EventQuery
import com.chuckiefan.somnipap.core.query.EventRecord
import com.chuckiefan.somnipap.core.query.MetricStatistics
import com.chuckiefan.somnipap.core.query.PeriodStatistics
import com.chuckiefan.somnipap.core.query.SessionDetail
import com.chuckiefan.somnipap.core.query.SessionListItem
import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.core.query.TherapySettingsAt
import com.chuckiefan.somnipap.core.query.TrendPointSeries
import com.chuckiefan.somnipap.core.query.TrendSeriesSet
import com.chuckiefan.somnipap.core.summary.SessionSummary
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.summary.TherapySettings
import com.chuckiefan.somnipap.core.trend.TrendChannel
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 查询桩:固定数据集(两夜),供 MCP 契约测试使用。
 * 日期 2026-11-30 / 12-01;AHI 4.5 / 5.5;每夜两事件;漏气序列三点。
 */
class StubSessionQuery : SessionQuery {
    val firstNight: LocalDate = LocalDate.of(2026, 11, 30)

    val secondNight: LocalDate = LocalDate.of(2026, 12, 1)

    override fun listSessions(from: LocalDate?, to: LocalDate?, limit: Int): List<SessionListItem> = listOf(
        SessionListItem(firstNight, 420.0, 4.5, 0.3, 8.0),
        SessionListItem(secondNight, 430.0, 5.5, 0.4, 9.0),
    ).filter { passesRange(it, from, to) }.takeLast(limit)

    override fun sessionDetail(date: LocalDate): SessionDetail? = if (date == firstNight || date == secondNight) {
        SessionDetail(
            sessionDate = date,
            startAt = date.atTime(21, 30, 5),
            endAt = date.atTime(23, 30, 5),
            utcOffset = "+08:00",
            durationMinutes = 420.0,
            summary = stubSummary(date),
            settings = null,
            fileCount = 2,
            unknownLabelCount = 0,
        )
    } else {
        null
    }

    override fun trendSeries(date: LocalDate, channels: Collection<TrendChannel>, intervalMinutes: Int): TrendSeriesSet? {
        if (date != firstNight && date != secondNight) {
            return null
        }
        return TrendSeriesSet(
            date,
            intervalMinutes,
            date.atTime(21, 30, 5),
            listOf(TrendPointSeries(TrendChannel.LEAK, 1, listOf(12.5))),
        )
    }

    override fun events(query: EventQuery): EventPage {
        val date = query.sessionDate
        if (date != firstNight && date != secondNight) {
            return EventPage(date, 0, false, emptyList())
        }
        val all =
            listOf(
                EventRecord(date.atTime(22, 30, 5), RespiratoryEventType.OBSTRUCTIVE_APNEA, 15.0),
                EventRecord(date.atTime(23, 30, 5), RespiratoryEventType.HYPOPNEA, 10.0),
            )
        val filtered = all.filter { query.type == null || it.type == query.type }
        val shown = filtered.drop(query.offset).take(query.limit)
        val end = query.offset + shown.size
        return EventPage(date, filtered.size, filtered.size > end, shown, end.takeIf { filtered.size > end })
    }

    override fun periodStatistics(from: LocalDate, to: LocalDate, metrics: Collection<SummaryMetric>): PeriodStatistics = PeriodStatistics(
        from,
        to,
        listSessions(from, to, 100),
        metrics.associateWith { MetricStatistics(2, 5.0, 5.0) },
    )

    override fun therapySettings(date: LocalDate?): TherapySettingsAt? {
        val at =
            when (date) {
                null -> secondNight
                firstNight -> firstNight
                secondNight -> secondNight
                else -> null
            } ?: return null
        return TherapySettingsAt(at, TherapySettings("APAP", 6.0, 12.0, "EPR", 2))
    }

    override fun deviceOverview(): DeviceOverview = DeviceOverview(
        serialNumber = "SN123456",
        brand = "ResMed",
        model = null,
        firmware = null,
        firstSessionDate = firstNight,
        lastSessionDate = secondNight,
        sessionCount = 2,
        lastImportAt = LocalDateTime.of(2026, 12, 2, 8, 0),
    )

    /* 范围过滤(闭区间) */
    private fun passesRange(item: SessionListItem, from: LocalDate?, to: LocalDate?): Boolean =
        (from == null || !item.sessionDate.isBefore(from)) && (to == null || !item.sessionDate.isAfter(to))

    /* 桩汇总:第一夜 AHI 4.5,第二夜 5.5 */
    private fun stubSummary(date: LocalDate): SessionSummary = SessionSummary(
        ahi = if (date == firstNight) 4.5 else 5.5,
        ai = 1.0,
        hi = 3.5,
        leakMedian = 0.2,
        leak95p = 0.3,
        leakMax = 0.5,
        pressureMedian = 8.0,
        pressure95p = 9.0,
        pressureMax = 10.0,
        tidalVolumeMedian = 450.0,
        minuteVentilationMedian = 6.0,
        maskOnMinutes = 420.0,
    )
}
