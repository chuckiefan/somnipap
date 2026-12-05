package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.store.biz.bo.MinuteAggregateBo
import com.chuckiefan.somnipap.store.biz.domain.TrendMinuteDomain
import com.chuckiefan.somnipap.store.biz.domain.TrendSampleDomain
import com.chuckiefan.somnipap.store.biz.domain.TrendTripletDomain
import com.chuckiefan.somnipap.store.biz.service.TrendMinuteService
import com.chuckiefan.somnipap.store.biz.service.TrendSampleService
import java.sql.Connection

/**
 * 分钟预聚合:把该夜全部 2 秒真相行按分钟归并出 min/mean/max 三元组。
 * 分钟表是查询服务层,导入与文件搬夜后整夜重建;跨文件重叠的样本合并进同一分钟。
 */
class AggregateMinuteAction {
    /** 整夜重建:读真相表 → 归并分钟 → 分钟表整夜替换 */
    fun rebuild(conn: Connection, sessionId: Long) {
        val samples = TrendSampleService().findBySession(conn, sessionId)
        TrendMinuteService().replaceSession(conn, sessionId, minuteRows(sessionId, samples))
    }

    /* 真相行归并为分钟行(按分钟序号升序) */
    private fun minuteRows(sessionId: Long, samples: List<TrendSampleDomain>): List<TrendMinuteDomain> {
        val grouped = LinkedHashMap<Long, MutableMap<TrendChannel, MutableList<Double>>>()
        samples.forEach { sample -> collect(grouped, sample) }
        return grouped.entries
            .sortedBy { it.key }
            .map { (minute, channels) -> rowOf(sessionId, minute, channels) }
    }

    /* 单行样本按分钟收集各通道值 */
    private fun collect(grouped: MutableMap<Long, MutableMap<TrendChannel, MutableList<Double>>>, sample: TrendSampleDomain) {
        val minute = sample.offsetSeconds / SECONDS_PER_MINUTE
        val channels = grouped.getOrPut(minute) { LinkedHashMap() }
        readers.forEach { (channel, read) ->
            val value = read(sample)
            if (value != null) {
                channels.getOrPut(channel) { ArrayList() }.add(value)
            }
        }
    }

    /* 分钟聚合组转分钟行(无数据的通道为 null 三元组) */
    private fun rowOf(sessionId: Long, minute: Long, channels: Map<TrendChannel, List<Double>>): TrendMinuteDomain = TrendMinuteDomain(
        sessionId = sessionId,
        minute = minute,
        leak = tripletOf(channels[TrendChannel.LEAK]),
        tidalVolume = tripletOf(channels[TrendChannel.TIDAL_VOLUME]),
        minuteVentilation = tripletOf(channels[TrendChannel.MINUTE_VENTILATION]),
        respiratoryRate = tripletOf(channels[TrendChannel.RESPIRATORY_RATE]),
        ipap = tripletOf(channels[TrendChannel.IPAP]),
        epap = tripletOf(channels[TrendChannel.EPAP]),
        therapyPressure = tripletOf(channels[TrendChannel.THERAPY_PRESSURE]),
        snoreIndex = tripletOf(channels[TrendChannel.SNORE_INDEX]),
        flowLimitation = tripletOf(channels[TrendChannel.FLOW_LIMITATION]),
        maskPressure = tripletOf(channels[TrendChannel.MASK_PRESSURE]),
    )

    /* 通道三元组:min/mean/max */
    private fun tripletOf(values: List<Double>?): TrendTripletDomain? {
        if (values.isNullOrEmpty()) {
            return null
        }
        return TrendTripletDomain(values.min(), values.average(), values.max())
    }

    /* 通道读取器:真相行的取值入口(映射表,避免超复杂分支) */
    private val readers: Map<TrendChannel, (TrendSampleDomain) -> Double?> =
        mapOf(
            TrendChannel.LEAK to { it.leak },
            TrendChannel.TIDAL_VOLUME to { it.tidalVolume },
            TrendChannel.MINUTE_VENTILATION to { it.minuteVentilation },
            TrendChannel.RESPIRATORY_RATE to { it.respiratoryRate },
            TrendChannel.IPAP to { it.ipap },
            TrendChannel.EPAP to { it.epap },
            TrendChannel.THERAPY_PRESSURE to { it.therapyPressure },
            TrendChannel.SNORE_INDEX to { it.snoreIndex },
            TrendChannel.FLOW_LIMITATION to { it.flowLimitation },
            TrendChannel.MASK_PRESSURE to { it.maskPressure },
        )

    private companion object {
        const val SECONDS_PER_MINUTE = 60L
    }
}
