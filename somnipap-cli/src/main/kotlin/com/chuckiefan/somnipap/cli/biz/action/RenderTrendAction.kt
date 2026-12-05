package com.chuckiefan.somnipap.cli.biz.action

import com.chuckiefan.somnipap.core.query.TrendSeriesSet

/** 聚合趋势渲染:每区间一行 时刻 值,过了午夜的时刻标注"次日",断点显示 - (纯函数,便于测试) */
class RenderTrendAction {
    fun render(set: TrendSeriesSet): List<String> {
        val lines = ArrayList<String>()
        set.series.forEach { series ->
            lines += "${series.channel}(${series.channel.unit ?: "-"},${set.intervalMinutes} 分钟):"
            series.points.forEachIndexed { index, value ->
                lines += "  ${clockOf(set, index)}  ${value?.let { "%.1f".format(it) } ?: "-"}"
            }
        }
        return lines
    }

    /* 区间起点时刻:治疗日从正午起算,过了午夜的时刻属次日 */
    private fun clockOf(set: TrendSeriesSet, bucket: Int): String {
        val minutes = NOON_MINUTE + bucket * set.intervalMinutes
        val wallClock = "%02d:%02d".format((minutes / MINUTES_PER_HOUR) % HOURS_PER_DAY, minutes % MINUTES_PER_HOUR)
        return if (minutes >= MINUTES_PER_DAY) "次日 $wallClock" else wallClock
    }

    private companion object {
        /* 治疗日从正午起算:0 点即 12:00 */
        const val NOON_MINUTE = 12 * 60

        const val MINUTES_PER_HOUR = 60

        const val HOURS_PER_DAY = 24

        const val MINUTES_PER_DAY = HOURS_PER_DAY * MINUTES_PER_HOUR
    }
}
