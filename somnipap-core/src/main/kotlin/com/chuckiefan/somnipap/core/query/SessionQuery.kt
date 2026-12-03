package com.chuckiefan.somnipap.core.query

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.trend.TrendChannel
import java.time.LocalDate

/**
 * 治疗夜数据查询接口:命令行核对命令与 MCP 查询工具共用的实现层。
 * 全部方法面向"正午切分的治疗夜"语义;查询不到对应夜时返回 null 或空集,
 * 不抛异常。
 */
interface SessionQuery {
    /** 夜列表:时间范围过滤(闭区间,任一端可省),按日期升序;limit 截断最新夜之后的部分 */
    fun listSessions(
        from: LocalDate?,
        to: LocalDate?,
        limit: Int,
    ): List<SessionListItem>

    /** 单夜详情:全部汇总指标、治疗设置与数据概况;该夜不存在时返回 null */
    fun sessionDetail(date: LocalDate): SessionDetail?

    /** 聚合趋势序列:指定通道按分钟区间聚合;该夜不存在时返回 null */
    fun trendSeries(
        date: LocalDate,
        channels: Collection<TrendChannel>,
        intervalMinutes: Int,
    ): TrendSeriesSet?

    /** 事件列表:按类型过滤(可省),返回截断标记与事件总数;该夜不存在时返回空页 */
    fun events(
        date: LocalDate,
        type: RespiratoryEventType?,
        limit: Int,
    ): EventPage

    /** 跨夜统计:区间内逐夜序列与所选指标的均值/中位数 */
    fun periodStatistics(
        from: LocalDate,
        to: LocalDate,
        metrics: Collection<SummaryMetric>,
    ): PeriodStatistics

    /** 治疗设置:date 为 null 时取最新夜;查询不到时返回 null */
    fun therapySettings(date: LocalDate?): TherapySettingsAt?

    /** 设备概况:唯一设备的标识与数据覆盖范围;库中无数据时返回 null */
    fun deviceOverview(): DeviceOverview?
}
