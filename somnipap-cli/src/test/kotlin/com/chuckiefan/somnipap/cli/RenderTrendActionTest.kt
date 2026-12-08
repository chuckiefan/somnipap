package com.chuckiefan.somnipap.cli

import com.chuckiefan.somnipap.cli.biz.action.RenderTrendAction
import com.chuckiefan.somnipap.core.query.TrendPointSeries
import com.chuckiefan.somnipap.core.query.TrendSeriesSet
import com.chuckiefan.somnipap.core.trend.TrendChannel
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate

/** 聚合趋势渲染:时刻自夜起点按区间推算(夜起点未知时按治疗日正午起算),过了午夜标注次日,不出现 24 点以后的钟点 */
class RenderTrendActionTest {
    @Test
    fun `夜起点未知时按治疗日正午起算且午夜后标注次日`() {
        /* 夜起点未知:按正午起算,5 分钟一格共 150 格,第 144 格是次日 00:00 */
        val series = TrendPointSeries(TrendChannel.LEAK, BUCKETS, List(BUCKETS) { 10.0 })
        val set = TrendSeriesSet(LocalDate.of(2026, 11, 30), 5, null, listOf(series))

        val lines = RenderTrendAction().render(set)

        assertThat(lines).hasSize(BUCKETS + 1)
        assertThat(lines[1]).startsWith("  12:00")
        assertThat(lines[144]).startsWith("  23:55")
        assertThat(lines[145]).startsWith("  次日 00:00")
        assertThat(lines.last()).startsWith("  次日 00:25")
    }

    @Test
    fun `夜起点不在正午时按夜起点推算时刻`() {
        /* 夜起点 21:30:05,5 分钟一格:第 0 格是 21:30,第 2 格是 21:40,中间的断点照常推算 */
        val night = LocalDate.of(2026, 11, 30)
        val series = TrendPointSeries(TrendChannel.LEAK, 3, listOf(10.0, null, 10.0))
        val set = TrendSeriesSet(night, 5, night.atTime(21, 30, 5), listOf(series))

        val lines = RenderTrendAction().render(set)

        assertThat(lines[1]).startsWith("  21:30")
        assertThat(lines[2]).startsWith("  21:35")
        assertThat(lines[3]).startsWith("  21:40")
    }

    @Test
    fun `按夜起点推算的时刻过了午夜标注次日`() {
        /* 夜起点 23:50,60 分钟一格:第 0 格是 23:50,第 1 格是次日 00:50 */
        val night = LocalDate.of(2026, 11, 30)
        val series = TrendPointSeries(TrendChannel.LEAK, 2, listOf(10.0, 10.0))
        val set = TrendSeriesSet(night, 60, night.atTime(23, 50, 0), listOf(series))

        val lines = RenderTrendAction().render(set)

        assertThat(lines[1]).startsWith("  23:50")
        assertThat(lines[2]).startsWith("  次日 00:50")
    }

    private companion object {
        const val BUCKETS = 150
    }
}
