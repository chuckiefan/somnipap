package com.chuckiefan.somnipap.cli.biz.action

import com.chuckiefan.somnipap.core.query.TrendSeriesSet

/** 聚合趋势渲染:每区间一行 时刻 值。时刻自夜起点按区间推算(夜起点未知时按治疗日正午起算),过了午夜标注"次日",断点显示 - (纯函数,便于测试) */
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

    /* 区间起点时刻:自夜起点按区间序号推算,过了午夜的时刻属次日 */
    private fun clockOf(set: TrendSeriesSet, bucket: Int): String {
        val start = set.startAt ?: set.sessionDate.atTime(NOON_HOUR, 0)
        val time = start.plusMinutes(bucket * set.intervalMinutes.toLong())
        val wallClock = "%02d:%02d".format(time.hour, time.minute)
        return if (time.toLocalDate() > set.sessionDate) "次日 $wallClock" else wallClock
    }

    private companion object {
        /* 夜起点未知时的兜底:治疗日从正午起算 */
        const val NOON_HOUR = 12
    }
}
