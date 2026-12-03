package com.chuckiefan.somnipap.mcp.biz.action

import io.modelcontextprotocol.spec.McpSchema
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * sleep-report 提示模板:引导客户端模型先查数、后成文,按固定结构产出
 * 单夜睡眠报告。日期省略或写错时模板引导模型自行确认最近治疗日,不报错。
 */
class SleepReportPromptAction {
    /** 组装单夜报告的用户消息 */
    fun call(request: McpSchema.GetPromptRequest): McpSchema.GetPromptResult {
        val message =
            McpSchema.PromptMessage(McpSchema.Role.USER, McpSchema.TextContent.builder(textOf(arguments(request))).build())
        return McpSchema.GetPromptResult.builder(listOf(message)).description(DESCRIPTION).build()
    }

    /* 请求入参:兼容 SDK 不同版本给空参的情况 */
    private fun arguments(request: McpSchema.GetPromptRequest): Map<String, Any?> = request.arguments() ?: emptyMap()

    /* 治疗日参数:合法则内嵌;缺失或非法则引导模型先用 list_sessions 确认 */
    private fun textOf(args: Map<String, Any?>): String = dateAssignment(args) + REPORT_BODY

    /* 治疗日任务句:给定了日期就锁定该夜,否则交给模型先查 */
    private fun dateAssignment(args: Map<String, Any?>): String {
        val date = (args[DATE_ARGUMENT] as? String)?.let(::parseDate)
        return if (date != null) {
            "本次报告的治疗日:$date(治疗日按正午切分,正午到次日正午)。"
        } else {
            "本次报告的治疗日:先用 list_sessions 确认最近一个治疗日。"
        }
    }

    /* 解析治疗日,非法格式返回 null 走默认引导 */
    private fun parseDate(raw: String): LocalDate? = try {
        LocalDate.parse(raw)
    } catch (e: DateTimeParseException) {
        null
    }

    private companion object {
        const val DATE_ARGUMENT = "date"

        const val DESCRIPTION = "单夜睡眠报告:按固定结构汇总该夜 AHI、事件、漏气与压力走势"

        /* 查数步骤与报告骨架(固定不变的部分) */
        const val REPORT_BODY =
            """
请生成该夜的结构化睡眠报告;数据一律先通过 MCP 工具查询,再写报告:
1. 用 get_session_summary 取该夜总览(AHI/AI/HI、使用时长、漏气与压力指标)。
2. 用 list_respiratory_events 取事件清单,归纳类型构成与集中时段。
3. 用 get_session_trends(建议通道 LEAK、THERAPY_PRESSURE、MINUTE_VENTILATION)观察夜内走势,指出异常区间。
4. 需要近期对比时,用 get_period_statistics 取近 7 夜的均值再比较。

报告按以下结构输出:
## 概览(日期、使用时长、AHI 及其构成)
## 呼吸事件(次数、类型占比、时刻分布)
## 漏气与压力(中位数与 95 分位、峰值时段)
## 趋势观察(夜内走势与异常区间)
## 近期对比(与近 7 夜均值的变化,数据不足时省略本节)
## 提示(数据仅供个人参考,不构成医疗建议)

要求:数值必须引用工具返回的真实数据并带单位;查不到的项如实写"无数据",不得编造。"""
    }
}
