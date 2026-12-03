package com.chuckiefan.somnipap.mcp.biz.factory

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.mcp.biz.exceptions.McpArgumentException
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** 工具入参解析:Map 形态的 arguments 拆成强类型值;不合法即抛 McpArgumentException */
object McpArgsFactory {
    /** 日期参数(必填) */
    fun date(args: Map<String, Any?>, key: String): LocalDate =
        optionalDate(args, key) ?: throw McpArgumentException("缺少必填参数 $key", "补上 $key=yyyy-MM-dd 后重试")

    /** 日期参数(可省) */
    fun optionalDate(args: Map<String, Any?>, key: String): LocalDate? {
        val raw = optionalString(args, key) ?: return null
        return try {
            LocalDate.parse(raw)
        } catch (e: DateTimeParseException) {
            throw McpArgumentException("参数 $key 不是合法日期:$raw", "日期用 yyyy-MM-dd,例如 2026-11-30")
        }
    }

    /** 整数参数(默认值兜底,按 [bounds] 钳制) */
    fun int(args: Map<String, Any?>, key: String, bounds: IntBounds): Int {
        val raw = args[key] ?: return bounds.default
        val value =
            (raw as? Number)?.toInt() ?: throw McpArgumentException("参数 $key 不是整数:$raw", "$key 用整数")
        if (value < 1) {
            throw McpArgumentException("参数 $key 须为正整数:$value", "把 $key 调到 1 以上")
        }
        return value.coerceAtMost(bounds.max)
    }

    /* 整数参数的取值范围 */
    data class IntBounds(val default: Int, val max: Int)

    /** 分页偏移(非负整数;缺省 0,负数钳 0) */
    fun offset(args: Map<String, Any?>, key: String): Int {
        val raw = args[key] ?: return 0
        val value = (raw as? Number)?.toInt() ?: throw McpArgumentException("参数 $key 不是整数:$raw", "$key 用非负整数")
        return value.coerceAtLeast(0)
    }

    /** 字符串参数(可省) */
    fun optionalString(args: Map<String, Any?>, key: String): String? = (args[key] as? String)?.takeIf { it.isNotBlank() }

    /** 通道清单(可省,默认三通道;未知名报错并给出全部可选) */
    fun channels(args: Map<String, Any?>): List<TrendChannel> {
        val raw = args["channels"] as? List<*> ?: return defaultChannels()
        if (raw.isEmpty()) {
            return defaultChannels()
        }
        return raw.map { item ->
            val name = item?.toString() ?: ""
            TrendChannel.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?: throw McpArgumentException(
                    "未知通道:$name",
                    "可选通道:${TrendChannel.entries.joinToString(",") { it.name }}",
                )
        }.distinct()
    }

    /* 默认趋势通道 */
    private fun defaultChannels(): List<TrendChannel> = com.chuckiefan.somnipap.mcp.biz.catalog.McpLimits.TREND_DEFAULT_CHANNELS

    /** 事件类型(可省) */
    fun eventType(args: Map<String, Any?>): RespiratoryEventType? {
        val name = optionalString(args, "type") ?: return null
        return RespiratoryEventType.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: throw McpArgumentException(
                "未知事件类型:$name",
                "可选:${RespiratoryEventType.entries.joinToString(",") { it.name }}",
            )
    }

    /** 指标清单(可省,默认 AHI) */
    fun metrics(args: Map<String, Any?>): List<SummaryMetric> {
        val raw = args["metrics"] as? List<*> ?: return listOf(SummaryMetric.AHI)
        if (raw.isEmpty()) {
            return listOf(SummaryMetric.AHI)
        }
        return raw.map { item ->
            val name = item?.toString() ?: ""
            SummaryMetric.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?: throw McpArgumentException(
                    "未知指标:$name",
                    "可选:${SummaryMetric.entries.joinToString(",") { it.name }}",
                )
        }.distinct()
    }
}
