package com.chuckiefan.somnipap.cli.biz.action

import com.chuckiefan.somnipap.core.query.TrendSeriesSet

/** 聚合趋势渲染:每区间一行 时刻 值 单位;断点显示 - (纯函数,便于测试) */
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

    /* 区间起点时刻(以正午为治疗日 0 点) */
    private fun clockOf(set: TrendSeriesSet, bucket: Int): String {
        val minutes = bucket * set.intervalMinutes
        return "%02d:%02d".format(NOON_HOUR + minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
    }

    private companion object {
        /* 治疗日从正午起算,0 点即 12:00 */
        const val NOON_HOUR = 12

        const val MINUTES_PER_HOUR = 60
    }
}
