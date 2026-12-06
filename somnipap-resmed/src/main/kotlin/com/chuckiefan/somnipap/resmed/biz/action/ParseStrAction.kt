package com.chuckiefan.somnipap.resmed.biz.action

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.summary.TherapySettings
import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import com.chuckiefan.somnipap.resmed.biz.HeaderStart
import com.chuckiefan.somnipap.resmed.biz.NoonSplit
import com.chuckiefan.somnipap.resmed.biz.bo.DailySummaryBo
import com.chuckiefan.somnipap.resmed.biz.label.S10LabelCatalog
import com.chuckiefan.somnipap.resmed.biz.label.SettingCodes
import com.chuckiefan.somnipap.resmed.biz.label.SettingKey
import com.chuckiefan.somnipap.resmed.biz.label.SignalMapping
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * STR 每日汇总解析:每条数据记录携带一个治疗日的汇总信号值与治疗设置。
 *
 * 信号按 [S10LabelCatalog] 的 STR 分表查归宿:Summary 乘 scale 后进指标(NaN 丢弃),
 * Setting 汇进治疗设置,Recognized 跳过;未收录标签进未识别清单,数值不进指标。
 * 记录日期优先取 Date 信号(距 1970-01-01 的天数),缺失或 NaN 时按正午切分推算。
 * 治疗设置的 mode 与 eprType 是设备代码,经 [SettingCodes] 转成名称,未收录的代码为空。
 */
class ParseStrAction {
    fun parse(reader: EdfFileReader, relativePath: String): List<DailySummaryBo> {
        val records = StrRecords(reader, relativePath)
        return (0L until reader.header.recordCount).map { r -> records.dailySummary(r) }
    }

    /* 单个 STR 文件的解析上下文:信号归宿表逐记录装配 */
    private class StrRecords(private val reader: EdfFileReader, private val relativePath: String) {
        /* 信号序号 → 目录归宿;未收录为 null */
        private val mappings: Map<Int, SignalMapping?> =
            reader.signals.associate { it.index to S10LabelCatalog.signal(FileKind.STR, it.label) }

        /* Summary 归宿的信号(按文件内顺序) */
        private val summarySignals: List<Pair<Int, SignalMapping.Summary>> =
            mappings.mapNotNull { (index, mapping) ->
                val summary = mapping as? SignalMapping.Summary ?: return@mapNotNull null
                index to summary
            }

        /* Setting 归宿的信号(按文件内顺序) */
        private val settingSignals: List<Pair<Int, SignalMapping.Setting>> =
            mappings.mapNotNull { (index, mapping) ->
                val setting = mapping as? SignalMapping.Setting ?: return@mapNotNull null
                index to setting
            }

        /* 未收录标签清单(每条记录相同) */
        private val unknowns: List<UnknownLabel> =
            mappings.filterValues { it == null }.keys
                .map { index -> UnknownLabel(relativePath, UnknownLabelKind.SIGNAL, index, reader.signals[index].label) }

        /** 单条记录的解析产出 */
        fun dailySummary(recordIndex: Long): DailySummaryBo {
            val startedAt = recordStartedAt(recordIndex)
            return DailySummaryBo(
                sessionDate = sessionDate(recordIndex, startedAt),
                recordStartedAt = startedAt,
                metrics = metricsOf(recordIndex),
                settings = settingsOf(recordIndex),
                unknownLabels = unknowns,
            )
        }

        /* 记录起始时刻:文件头起始时刻加记录序号 × 记录时长 */
        private fun recordStartedAt(recordIndex: Long): LocalDateTime =
            headerStart.plusSeconds((recordIndex * reader.header.recordDurationSeconds).toLong())

        /* 文件头起始时刻(EDF 头不带时区,保持设备本地时间) */
        private val headerStart: LocalDateTime
            get() = HeaderStart.localDateTimeOf(reader.header.startAt)

        /* 记录日期:Date 信号的值有限时取它,否则按正午切分推算 */
        private fun sessionDate(recordIndex: Long, startedAt: LocalDateTime): LocalDate {
            val epochDays = dateSignalDays(recordIndex) ?: return NoonSplit.sessionDateOf(startedAt)
            return LocalDate.ofEpochDay(floor(epochDays).toLong())
        }

        /* Date 信号(距 1970-01-01 的天数)的记录值;无该信号或值无效时返回 null */
        private fun dateSignalDays(recordIndex: Long): Double? {
            val index = reader.signals.firstOrNull { it.label == LABEL_DATE }?.index ?: return null
            val days = reader.readRecord(index, recordIndex)[0]
            return days.takeIf { it.isFinite() }
        }

        /* 记录的指标值:Summary 映射乘 scale,NaN 不放 */
        private fun metricsOf(recordIndex: Long): Map<SummaryMetric, Double> {
            val metrics = LinkedHashMap<SummaryMetric, Double>()
            summarySignals.forEach { (index, mapping) -> collectMetric(metrics, sampleOf(index, recordIndex), mapping) }
            return metrics
        }

        /* 单信号的指标收集:样本乘 scale,结果有限才入表 */
        private fun collectMetric(metrics: MutableMap<SummaryMetric, Double>, sample: Double, mapping: SignalMapping.Summary) {
            val value = sample * mapping.scale
            if (value.isFinite()) {
                metrics[mapping.metric] = value
            }
        }

        /* 记录的治疗设置;五项全空时为 null */
        private fun settingsOf(recordIndex: Long): TherapySettings? {
            val values = settingValues(recordIndex)
            val settings =
                TherapySettings(
                    mode = codeNameOf(values[SettingKey.MODE], SettingCodes.MODE_NAMES),
                    minPressure = values[SettingKey.MIN_PRESSURE]?.takeIf { it.isFinite() },
                    maxPressure = values[SettingKey.MAX_PRESSURE]?.takeIf { it.isFinite() },
                    eprType = codeNameOf(values[SettingKey.EPR_TYPE], SettingCodes.EPR_TYPE_NAMES),
                    eprLevel = eprLevelOf(values),
                )
            return settings.takeUnless { it.isBlank() }
        }

        /* 设备代码转名称:物理值四舍五入成整数后查对照表;值缺失或代码未收录时为 null */
        private fun codeNameOf(value: Double?, names: Map<Int, String>): String? {
            if (value == null || !value.isFinite()) {
                return null
            }
            return names[value.roundToInt()]
        }

        /* 五项治疗设置是否全为空 */
        private fun TherapySettings.isBlank(): Boolean = listOf(mode, minPressure, maxPressure, eprType, eprLevel).all { it == null }

        /* Setting 映射信号的原始取值表(可能为 NaN) */
        private fun settingValues(recordIndex: Long): Map<SettingKey, Double> {
            val values = LinkedHashMap<SettingKey, Double>()
            settingSignals.forEach { (index, mapping) -> values[mapping.key] = sampleOf(index, recordIndex) }
            return values
        }

        /* EPR 级别:开关等于 1 时取档位四舍五入,否则为空 */
        private fun eprLevelOf(values: Map<SettingKey, Double>): Int? {
            val enable = values[SettingKey.EPR_ENABLE] ?: return null
            val level = values[SettingKey.EPR_LEVEL] ?: return null
            val enabled = enable.isFinite() && level.isFinite() && enable == EPR_ENABLE_ON
            return if (enabled) level.roundToInt() else null
        }

        /* 记录 r 里信号的首样本 */
        private fun sampleOf(index: Int, recordIndex: Long): Double = reader.readRecord(index, recordIndex)[0]
    }

    private companion object {
        /* STR 的日期信号标签(格式事实底册:值为距 1970-01-01 的天数) */
        const val LABEL_DATE = "Date"

        /* EPR 开关的启用值 */
        const val EPR_ENABLE_ON = 1.0
    }
}
