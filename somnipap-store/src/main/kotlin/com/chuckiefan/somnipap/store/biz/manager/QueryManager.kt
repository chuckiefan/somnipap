package com.chuckiefan.somnipap.store.biz.manager

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.query.DeviceOverview
import com.chuckiefan.somnipap.core.query.EventPage
import com.chuckiefan.somnipap.core.query.EventQuery
import com.chuckiefan.somnipap.core.query.PeriodStatistics
import com.chuckiefan.somnipap.core.query.SessionDetail
import com.chuckiefan.somnipap.core.query.SessionListItem
import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.core.query.TherapySettingsAt
import com.chuckiefan.somnipap.core.query.TrendSeriesSet
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.store.biz.action.DeviceOverviewAction
import com.chuckiefan.somnipap.store.biz.action.EventListAction
import com.chuckiefan.somnipap.store.biz.action.IntegrityCheckAction
import com.chuckiefan.somnipap.store.biz.action.LatestDeviceAction
import com.chuckiefan.somnipap.store.biz.action.ListSessionsAction
import com.chuckiefan.somnipap.store.biz.action.PeriodStatsAction
import com.chuckiefan.somnipap.store.biz.action.SessionDetailAction
import com.chuckiefan.somnipap.store.biz.action.SettingsQueryAction
import com.chuckiefan.somnipap.store.biz.action.TrendSeriesAction
import com.chuckiefan.somnipap.store.biz.action.UnknownLabelsAction
import com.chuckiefan.somnipap.store.biz.bo.SessionUnknownLabelsBo
import com.chuckiefan.somnipap.store.biz.exceptions.StoreException
import com.chuckiefan.somnipap.store.biz.param.PeriodQueryParam
import com.chuckiefan.somnipap.store.biz.param.SessionRangeParam
import com.chuckiefan.somnipap.store.biz.param.TrendQueryParam
import com.chuckiefan.somnipap.store.biz.wrapper.DatabaseWrapper
import java.sql.Connection
import java.sql.SQLException
import java.time.LocalDate

/**
 * 查询编排:实现 core 的查询接口,命令行核对命令与 MCP 查询工具共用。
 * 连接按查询打开关闭;读取失败统一翻译为 StoreException。
 */
class QueryManager(private val database: DatabaseWrapper) : SessionQuery {
    override fun listSessions(from: LocalDate?, to: LocalDate?, limit: Int): List<SessionListItem> = read { conn ->
        val range =
            SessionRangeParam(
                latestDeviceId(conn),
                from,
                to,
                limit.coerceAtLeast(MIN_LIMIT),
                newestFirst = NEWEST_FIRST,
            )
        ListSessionsAction().list(conn, range)
    }

    override fun sessionDetail(date: LocalDate): SessionDetail? = read { conn -> SessionDetailAction().detail(conn, date) }

    override fun trendSeries(date: LocalDate, channels: Collection<TrendChannel>, intervalMinutes: Int): TrendSeriesSet? =
        read { conn -> TrendSeriesAction().series(conn, TrendQueryParam(date, channels, intervalMinutes)) }

    override fun events(query: EventQuery): EventPage = read { conn ->
        EventListAction().page(
            conn,
            query.copy(limit = query.limit.coerceAtLeast(MIN_LIMIT), offset = query.offset.coerceAtLeast(MIN_LIMIT)),
        )
    }

    override fun periodStatistics(from: LocalDate, to: LocalDate, metrics: Collection<SummaryMetric>): PeriodStatistics =
        read { conn -> PeriodStatsAction().statistics(conn, PeriodQueryParam(from, to, metrics)) }

    override fun therapySettings(date: LocalDate?): TherapySettingsAt? = read { conn -> SettingsQueryAction().settings(conn, date) }

    override fun deviceOverview(): DeviceOverview? = read { conn -> DeviceOverviewAction().overview(conn) }

    /** 未识别标签按夜归组(doctor 报告,不属于 SessionQuery 接口) */
    fun unknownLabels(): List<SessionUnknownLabelsBo> = read { conn -> UnknownLabelsAction().list(conn) }

    /** 数据库完整性问题清单(doctor 报告,不属于 SessionQuery 接口);空表示通过 */
    fun integrityIssues(): List<String> = read { conn -> IntegrityCheckAction().check(conn) }

    /* 查询公共路径:连接开关与异常翻译(StoreException 由内层原样抛出) */
    private fun <T> read(block: (Connection) -> T): T {
        val conn = database.open()
        try {
            return block(conn)
        } catch (e: SQLException) {
            throw StoreException("查询失败: ${e.message}", e)
        } finally {
            conn.close()
        }
    }

    /* 最新设备的 id(无设备时查询返回空,由各 action 兜住) */
    private fun latestDeviceId(conn: Connection): Long = LatestDeviceAction().latest(conn)?.id ?: NO_DEVICE

    private companion object {
        /* 无设备时的占位:查询结果必然为空表 */
        const val NO_DEVICE = -1L

        /* 外部入参的条数下限:负数会绕过截断(SQLite 负 LIMIT 等于不限制) */
        const val MIN_LIMIT = 0

        /* 夜列表是模型的入口,超限时保留最近的夜 */
        const val NEWEST_FIRST = true
    }
}
