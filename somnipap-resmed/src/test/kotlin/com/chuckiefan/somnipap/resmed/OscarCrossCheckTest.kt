package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.event.RespiratoryEvent
import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.SessionInventory
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.core.trend.TrendSeries
import com.chuckiefan.somnipap.resmed.api.sdk.ResMedS10Adapter
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * OSCAR 对照验证入口:夜息从真实卡读出的呼吸事件与 2 秒趋势样本,与项目方用 OSCAR 导出的同一张卡的详细数据逐项比对。
 *
 * OSCAR 的导出只当作对照数据(事件清单与阶梯式的通道取值),不涉及其源码与文档。
 * 卡与导出都不在版本库中,各经系统属性传入目录:
 *
 * ```
 * ./gradlew :somnipap-resmed:test -Dsomnipap.card=<卡根目录> -Dsomnipap.oscar=<OSCAR 导出所在目录>
 * ```
 *
 * 两个属性缺任何一个时本测试自动跳过;给了路径但目录不存在时测试失败。
 * 导出目录下所有 CSV 里的详细数据行会合并(文件名带项目方的姓名,不打印);导出没有可用的表头,靠第三列的名称区分。
 * 可比范围是 OSCAR 有数据的那些 PLD 文件的时间段:段内的呼吸事件应逐条相同,段内从 OSCAR 首行起的每个趋势样本
 * 应与 OSCAR 的阶梯取值相等。输出只有计数,断言失败消息只带计数,不携带任何事件时刻或样本数值。
 */
class OscarCrossCheckTest {
    @Test
    fun `夜息读出的事件与趋势样本和 OSCAR 导出逐项一致`() {
        val card = System.getProperty("somnipap.card")
        val oscarDir = System.getProperty("somnipap.oscar")
        Assumptions.assumeTrue(card != null && oscarDir != null, "未提供 -Dsomnipap.card 与 -Dsomnipap.oscar,跳过 OSCAR 对照")

        /* 显式给了路径却不存在,是使用上的错误,必须失败而不是当作跳过 */
        val root = Path.of(card)
        val exportDir = Path.of(oscarDir)
        check(Files.isDirectory(root)) { "卡根目录不存在:$root" }
        check(Files.isDirectory(exportDir)) { "OSCAR 导出目录不存在:$exportDir" }

        val adapter = ResMedS10Adapter()
        val inventory = adapter.readCardInventory(root)
        val export = OscarDetailsExport.load(exportDir)
        val counts = CrossCheck(adapter, root, export).perform(inventory)
        printSummary(export, counts)
        counts.assertConsistent()
    }

    /* 汇总打印:只有计数 */
    private fun printSummary(export: OscarDetailsExport, counts: CrossCheckCounts) {
        println("OSCAR 对照汇总(仅计数):")
        println(
            "  OSCAR 详细数据 ${export.rowCount} 行,与卡上 ${counts.files} 个 PLD 文件重叠;" +
                "这些时间段内的事件:OSCAR ${counts.eventsOscar} 条,夜息 ${counts.eventsSomnipap} 条," +
                "仅 OSCAR 有 ${counts.eventsOnlyOscar} 条,仅夜息有 ${counts.eventsOnlySomnipap} 条",
        )
        OscarNames.CHANNELS.forEach { println("  通道 ${it.name}:${counts.channel(it.name)}") }
        println("  首行不在采样网格上的序列 ${counts.offGridSeries} 个")
        println("  未识别的 OSCAR 名称:${export.unknownNames}")
    }
}

/* OSCAR 详细数据里认识的名称 */
private object OscarNames {
    /* 流量受限在夜息里是百分数,在 OSCAR 里是 0 到 1 的比值 */
    private const val RATIO_SCALE = 0.01
    private const val UNIT_SCALE = 1.0

    /* 三条通道:OSCAR 的名称、对应的趋势通道、夜息样本换算到 OSCAR 单位的系数 */
    val CHANNELS: List<ChannelMapping> =
        listOf(
            ChannelMapping("Pressure", TrendChannel.THERAPY_PRESSURE, UNIT_SCALE),
            ChannelMapping("EPAP", TrendChannel.EPAP, UNIT_SCALE),
            ChannelMapping("FLG", TrendChannel.FLOW_LIMITATION, RATIO_SCALE),
        )

    /* OSCAR 的事件名称 → 事件类型 */
    private val EVENT_TYPES: Map<String, RespiratoryEventType> =
        mapOf(
            "Obstructive" to RespiratoryEventType.OBSTRUCTIVE_APNEA,
            "Hypopnea" to RespiratoryEventType.HYPOPNEA,
            "ClearAirway" to RespiratoryEventType.CENTRAL_APNEA,
        )

    fun eventTypeOf(name: String): RespiratoryEventType? = EVENT_TYPES[name]

    fun isUnknown(name: String): Boolean = EVENT_TYPES.containsKey(name).not() && CHANNELS.none { it.name == name }
}

/* OSCAR 的一条通道:名称、对应的趋势通道、夜息样本换算到 OSCAR 单位的系数 */
private data class ChannelMapping(val name: String, val channel: TrendChannel, val scale: Double)

/* OSCAR 详细数据里的一行:时刻、名称、数值 */
private data class OscarRow(val time: LocalDateTime, val name: String, val value: Double)

/* 归一化后的事件(类型、时刻、时长);时长 0 与缺失视为同一种(OSCAR 把低通气的时长写成 0) */
private data class EventKey(val type: RespiratoryEventType, val time: LocalDateTime, val durationSeconds: Double?) {
    companion object {
        fun of(event: RespiratoryEvent): EventKey = EventKey(event.type, event.occurredAt, normalized(event.durationSeconds))

        fun ofOscar(row: OscarRow, type: RespiratoryEventType): EventKey = EventKey(type, row.time, normalized(row.value))

        private fun normalized(duration: Double?): Double? = duration?.takeIf { it > 0 }
    }
}

/* OSCAR 详细数据导出:四列(时刻、会话参照、名称、数值) */
private class OscarDetailsExport(rows: List<OscarRow>) {
    /* 全部行:去重后按时刻升序(同一时刻的行保持 CSV 的文件名序与其中的行序) */
    val rows: List<OscarRow> = rows.distinct().sortedBy { it.time }
    private val steps: Map<String, OscarStep> = OscarNames.CHANNELS.associate { it.name to OscarStep(rowsOf(it.name)) }

    val rowCount: Int
        get() = rows.size

    /* 导出里认识的事件行,归一化成(类型、时刻、时长) */
    val events: List<EventKey>
        get() = rows.mapNotNull { row -> OscarNames.eventTypeOf(row.name)?.let { EventKey.ofOscar(row, it) } }

    /* 不认识的名称及出现次数 */
    val unknownNames: Map<String, Int>
        get() = rows.filter { OscarNames.isUnknown(it.name) }.groupingBy { it.name }.eachCount()

    fun rowsOf(name: String): List<OscarRow> = rows.filter { it.name == name }

    fun step(name: String): OscarStep = steps.getValue(name)

    /* 给定时间范围内是否有任一条可比通道的行 */
    fun covers(range: TimeRange): Boolean =
        steps.values.any { step -> step.firstIndexAtOrAfter(range.start)?.let { range.contains(step.rows[it].time) } == true }

    companion object {
        private const val OSCAR_COLUMNS = 4
        private const val TIME_COLUMN = 0
        private const val NAME_COLUMN = 2
        private const val VALUE_COLUMN = 3

        /* 加载导出目录:合并目录下所有 CSV 里的详细数据行;一行都没有时失败 */
        fun load(dir: Path): OscarDetailsExport {
            val rows = csvFiles(dir).flatMap { parse(it) }
            check(rows.isNotEmpty()) { "导出目录里没有可识别的 OSCAR 详细数据(四列,时刻与数值可解析)" }
            return OscarDetailsExport(rows)
        }

        /* 导出目录下的 CSV 按文件名排序,合并结果不依赖目录的枚举顺序 */
        private fun csvFiles(dir: Path): List<Path> =
            Files.list(dir).use { files -> files.filter { Files.isRegularFile(it) && isCsvName(it) }.sorted().toList() }

        private fun isCsvName(path: Path): Boolean = path.fileName.toString().contains("csv", ignoreCase = true)

        /* 解析一份导出:跳过表头,只收四列且时刻、数值都可解析的行 */
        private fun parse(path: Path): List<OscarRow> = Files.readAllLines(path, Charsets.ISO_8859_1).drop(1).mapNotNull { rowOf(it) }

        private fun rowOf(line: String): OscarRow? {
            val cells = line.trim().split(',')
            val time = cells.getOrNull(TIME_COLUMN)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            val value = cells.getOrNull(VALUE_COLUMN)?.toDoubleOrNull()
            if (cells.size != OSCAR_COLUMNS || time == null || value == null) {
                return null
            }
            return OscarRow(time, cells[NAME_COLUMN], value)
        }
    }
}

/* 某个通道在 OSCAR 里的阶梯取值:行按时刻升序,同一时刻只留最后一行(变化点先后写旧值与新值) */
private class OscarStep(rows: List<OscarRow>) {
    val rows: List<OscarRow> = collapseSameTime(rows)

    /* 不早于给定时刻的第一行下标;没有时为空 */
    fun firstIndexAtOrAfter(time: LocalDateTime): Int? {
        var low = 0
        var high = rows.size
        while (low < high) {
            val middle = (low + high) / 2
            if (rows[middle].time.isBefore(time)) {
                low = middle + 1
            } else {
                high = middle
            }
        }
        return low.takeIf { it < rows.size }
    }

    /* 从 from 起推进到不晚于给定时刻的最后一行 */
    fun lastIndexAtOrBefore(from: Int, time: LocalDateTime): Int {
        var index = from
        while (index + 1 < rows.size && !rows[index + 1].time.isAfter(time)) {
            index++
        }
        return index
    }

    private companion object {
        /* 同一时刻只留最后一行 */
        fun collapseSameTime(rows: List<OscarRow>): List<OscarRow> {
            val byTime = LinkedHashMap<LocalDateTime, OscarRow>()
            rows.forEach { byTime[it.time] = it }
            return byTime.values.toList()
        }
    }
}

/* 阶梯取值的游标:记住当前行下标,随样本时刻向后推进 */
private class StepCursor(private val step: OscarStep, private var rowIndex: Int, val startTime: LocalDateTime) {
    /* 推进到不晚于给定时刻的最后一行并返回其取值 */
    fun valueAt(time: LocalDateTime): Double {
        rowIndex = step.lastIndexAtOrBefore(rowIndex, time)
        return step.rows[rowIndex].value
    }
}

/* 趋势序列的采样网格:样本的时刻、序列的结束时刻、时刻对应的样本序号 */
private object SampleGrid {
    private const val NANOS_PER_SECOND = 1_000_000_000.0

    /* 第 index 个样本的时刻 */
    fun timeOf(series: TrendSeries, index: Int): LocalDateTime = series.startedAt.plusNanos(index * intervalNanos(series))

    /* 序列的结束时刻(最后一个样本之后) */
    fun endOf(series: TrendSeries): LocalDateTime = timeOf(series, series.sampleCount.toInt())

    /* 时刻对应的样本序号;不在网格上或超出序列时返回 -1 */
    fun indexOf(series: TrendSeries, time: LocalDateTime): Int {
        val nanos = Duration.between(series.startedAt, time).toNanos()
        val interval = intervalNanos(series)
        if (nanos < 0 || nanos % interval != 0L) {
            return -1
        }
        return (nanos / interval).toInt().takeIf { it < series.sampleCount } ?: -1
    }

    private fun intervalNanos(series: TrendSeries): Long = (series.sampleIntervalSeconds * NANOS_PER_SECOND).roundToLong()
}

/* 一段时间范围(闭区间) */
private data class TimeRange(val start: LocalDateTime, val end: LocalDateTime) {
    fun contains(time: LocalDateTime): Boolean = !time.isBefore(start) && !time.isAfter(end)
}

/* 可比范围:与 OSCAR 重叠的各 PLD 文件的时间段 */
private class Coverage(ranges: List<TimeRange>) {
    private val ranges: List<TimeRange> = ranges

    fun contains(time: LocalDateTime): Boolean = ranges.any { it.contains(time) }
}

/* 卡上的一个 PLD 文件:时间范围与其中各趋势通道的序列 */
private class PldFile(val series: List<TrendSeries>) {
    val range = TimeRange(series.first().startedAt, SampleGrid.endOf(series.first()))

    fun seriesOf(channel: TrendChannel): TrendSeries? = series.firstOrNull { it.channel == channel }

    companion object {
        /* 某夜来自各 PLD 文件的序列,按来源文件归组 */
        fun of(session: SessionInventory): List<PldFile> {
            val pldPaths = session.files.filter { it.kind == FileKind.PLD }.map { it.path }.toSet()
            return session.trends.filter { it.sourcePath in pldPaths }.groupBy { it.sourcePath }.values.map { PldFile(it) }
        }
    }
}

/* 单个通道的对照计数 */
private class ChannelCount {
    var series = 0
    var samples = 0
    var mismatches = 0
    var missing = 0

    /* 单个样本的核对:夜息样本换算到 OSCAR 的单位后应与 OSCAR 的阶梯取值相等 */
    fun check(sample: Double?, expected: Double, scale: Double) {
        samples++
        if (sample == null) {
            missing++
        } else if (abs(sample * scale - expected) > TOLERANCE) {
            mismatches++
        }
    }

    /* 一致性断言:有可比样本,且没有取值不同或缺失的样本 */
    fun assertConsistent(name: String) {
        check(samples > 0) { "通道 $name 没有可比样本" }
        check(mismatches == 0 && missing == 0) { "通道 $name 取值不同 $mismatches 个,缺失 $missing 个" }
    }

    override fun toString(): String = "序列 $series 个,样本 $samples 个,取值不同 $mismatches 个,缺失 $missing 个"

    private companion object {
        const val TOLERANCE = 1e-9
    }
}

/* 对照计数:文件的个数、事件的条数与只在一边的条数,各通道的序列与样本计数 */
private class CrossCheckCounts {
    var files = 0
    var eventsOscar = 0
    var eventsSomnipap = 0
    var eventsOnlyOscar = 0
    var eventsOnlySomnipap = 0
    var offGridSeries = 0
    private val channels: Map<String, ChannelCount> = OscarNames.CHANNELS.associate { it.name to ChannelCount() }

    fun channel(name: String): ChannelCount = channels.getValue(name)

    /* 一致性断言:可比范围内事件逐条相同,每个通道都有可比样本且全部一致 */
    fun assertConsistent() {
        check(eventsOnlyOscar == 0 && eventsOnlySomnipap == 0) {
            "可比范围内事件不一致:仅 OSCAR 有 $eventsOnlyOscar 条,仅夜息有 $eventsOnlySomnipap 条"
        }
        check(offGridSeries == 0) { "有 $offGridSeries 个序列的首行不在采样网格上" }
        channels.forEach { (name, count) -> count.assertConsistent(name) }
    }
}

/* 对照执行者:在可比范围内比对事件,再逐个 PLD 文件比对样本;只累计计数 */
private class CrossCheck(private val adapter: ResMedS10Adapter, private val root: Path, private val export: OscarDetailsExport) {
    private val counts = CrossCheckCounts()

    fun perform(inventory: CardInventory): CrossCheckCounts {
        val files = inventory.sessions.flatMap { PldFile.of(it) }.filter { export.covers(it.range) }
        check(files.isNotEmpty()) { "OSCAR 导出的时间范围与卡上的趋势数据没有重叠" }
        counts.files = files.size
        compareEvents(inventory, Coverage(files.map { it.range }))
        files.forEach { compareFile(it) }
        return counts
    }

    /* 事件比对:可比范围内两边的事件(类型、时刻、时长)应逐条相同 */
    private fun compareEvents(inventory: CardInventory, coverage: Coverage) {
        val expected = export.events.filter { coverage.contains(it.time) }
        val actual = inventory.sessions.flatMap { it.events }.map(EventKey::of).filter { coverage.contains(it.time) }
        counts.eventsOscar = expected.size
        counts.eventsSomnipap = actual.size
        counts.eventsOnlyOscar = unmatched(expected, actual)
        counts.eventsOnlySomnipap = unmatched(actual, expected)
    }

    /* a 里在 b 中配不上对的条数(多重集差的大小) */
    private fun unmatched(a: List<EventKey>, b: List<EventKey>): Int {
        val pool = b.toMutableList()
        return a.count { !pool.remove(it) }
    }

    /* 单个 PLD 文件:三条可比通道各比一次 */
    private fun compareFile(file: PldFile) {
        OscarNames.CHANNELS.forEach { mapping -> file.seriesOf(mapping.channel)?.let { compareTrend(it, mapping) } }
    }

    /* 单个趋势序列:OSCAR 在序列范围内没有行时跳过;首行落在序列末尾之后也跳过 */
    private fun compareTrend(series: TrendSeries, mapping: ChannelMapping) {
        val step = export.step(mapping.name)
        val firstIndex = step.firstIndexAtOrAfter(series.startedAt) ?: return
        val firstTime = step.rows[firstIndex].time
        if (!firstTime.isBefore(SampleGrid.endOf(series))) {
            return
        }
        compareSamples(series, mapping, StepCursor(step, firstIndex, firstTime))
    }

    /* 从 OSCAR 在该序列内的首行起逐个样本核对;首行不在采样网格上时只记数 */
    private fun compareSamples(series: TrendSeries, mapping: ChannelMapping, cursor: StepCursor) {
        val firstSample = SampleGrid.indexOf(series, cursor.startTime)
        if (firstSample < 0) {
            counts.offGridSeries++
            return
        }
        val samples = adapter.readSamples(root, series)
        val tally = counts.channel(mapping.name)
        tally.series++
        for (index in firstSample until samples.size) {
            tally.check(samples[index], cursor.valueAt(SampleGrid.timeOf(series, index)), mapping.scale)
        }
    }
}
