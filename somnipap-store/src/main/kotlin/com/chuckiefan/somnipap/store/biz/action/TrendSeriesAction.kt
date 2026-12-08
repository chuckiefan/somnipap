package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.query.TrendPointSeries
import com.chuckiefan.somnipap.core.query.TrendSeriesSet
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.store.biz.bo.MinuteAggregateBo
import com.chuckiefan.somnipap.store.biz.factory.DomainFactory
import com.chuckiefan.somnipap.store.biz.param.MinuteRangeParam
import com.chuckiefan.somnipap.store.biz.param.TrendQueryParam
import com.chuckiefan.somnipap.store.biz.service.DeviceService
import com.chuckiefan.somnipap.store.biz.service.SessionService
import com.chuckiefan.somnipap.store.biz.service.TrendMinuteService
import java.sql.Connection
import java.time.LocalDate

/**
 * 聚合趋势查询:从分钟预聚合表按区间归并;点值为区间内分钟均值的均值,
 * 该区间无样本时为断点(null);尾部空区间截断,不留无效点。
 * 分钟序号相对夜起点,结果以夜起点作时间锚点。
 */
class TrendSeriesAction {
    /** 查询该夜的聚合趋势;该夜不存在时返回 null */
    fun series(conn: Connection, param: TrendQueryParam): TrendSeriesSet? {
        require(param.intervalMinutes > 0) { "聚合区间须为正: ${param.intervalMinutes}" }
        val device = DeviceService().findLatest(conn) ?: return null
        val session = SessionService().findByDate(conn, device.id, param.sessionDate) ?: return null
        val sessionId = requireNotNull(session.id) { "夜行缺少主键" }
        val minutes = TrendMinuteService().listByRange(conn, MinuteRangeParam(sessionId, 0, MINUTES_PER_DAY - 1))
        return TrendSeriesSet(param.sessionDate, param.intervalMinutes, session.startAt, seriesOf(param, minutes))
    }

    /* 逐通道聚合出点列 */
    private fun seriesOf(param: TrendQueryParam, minutes: List<MinuteAggregateBo>): List<TrendPointSeries> =
        param.channels.mapNotNull { channel -> seriesLine(param.intervalMinutes, channel, minutes) }

    /* 单通道点列:按区间归并分钟均值,尾部空区间截断 */
    private fun seriesLine(intervalMinutes: Int, channel: TrendChannel, minutes: List<MinuteAggregateBo>): TrendPointSeries? {
        val bucketValues = LinkedHashMap<Int, MutableList<Double>>()
        minutes.forEach { row ->
            row.triplets[channel]?.mean?.let { mean ->
                bucketValues.getOrPut((row.minute / intervalMinutes).toInt()) { ArrayList() }.add(mean)
            }
        }
        if (bucketValues.isEmpty()) {
            return null
        }
        val lastBucket = bucketValues.keys.max()
        val points = (0..lastBucket).map { bucket -> bucketValues[bucket]?.average() }
        return TrendPointSeries(channel, points.size, points)
    }

    private companion object {
        /* 夜内分钟偏移的上限(治疗夜是正午到次日正午,夜起点落在其中,偏移不足 24 小时) */
        const val MINUTES_PER_DAY = 24L * 60
    }
}
