package com.chuckiefan.somnipap.cli

import com.chuckiefan.somnipap.cli.biz.action.RenderTrendAction
import com.chuckiefan.somnipap.core.query.TrendPointSeries
import com.chuckiefan.somnipap.core.query.TrendSeriesSet
import com.chuckiefan.somnipap.core.trend.TrendChannel
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate

/** 聚合趋势渲染:时刻从正午起算,过了午夜标注次日,不出现 24 点以后的钟点 */
class RenderTrendActionTest {
    @Test
    fun `午夜后的时刻标注次日`() {
        /* 5 分钟一格共 150 格:第 144 格是次日 00:00 */
        val series = TrendPointSeries(TrendChannel.LEAK, BUCKETS, List(BUCKETS) { 10.0 })
        val set = TrendSeriesSet(LocalDate.of(2026, 11, 30), 5, listOf(series))

        val lines = RenderTrendAction().render(set)

        assertThat(lines).hasSize(BUCKETS + 1)
        assertThat(lines[1]).startsWith("  12:00")
        assertThat(lines[144]).startsWith("  23:55")
        assertThat(lines[145]).startsWith("  次日 00:00")
        assertThat(lines.last()).startsWith("  次日 00:25")
    }

    private companion object {
        const val BUCKETS = 150
    }
}
