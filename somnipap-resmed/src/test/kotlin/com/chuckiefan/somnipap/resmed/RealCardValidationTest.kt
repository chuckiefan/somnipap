package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.SessionInventory
import com.chuckiefan.somnipap.resmed.api.sdk.ResMedS10Adapter
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import java.time.format.DateTimeFormatter
import java.util.TreeMap

/**
 * 真实卡验证入口:对真实 SD 卡副本跑全卡装配,做结构断言并汇总计数,供与首轮普查结果人工比对。
 *
 * 真实卡不在版本库中。验证方式:
 *
 * ```
 * ./gradlew :somnipap-resmed:test -Dsomnipap.card=<卡根目录>
 * ```
 *
 * 相对路径按仓库根目录解析。未提供该属性时本测试自动跳过;提供了路径但目录不存在时测试失败。
 * 输出只有计数与结构结论,断言失败消息只带下标、路径或计数,不携带任何逐夜数值。
 */
class RealCardValidationTest {
    @Test
    fun `真实卡结构断言并汇总计数`() {
        val card = System.getProperty("somnipap.card")
        Assumptions.assumeTrue(card != null, "未提供 -Dsomnipap.card,跳过真实卡验证")

        /* 显式给了路径却不存在,是使用上的错误,必须失败而不是当作跳过 */
        val root = Path.of(card)
        check(Files.exists(root)) { "卡根目录不存在:$root" }

        val inventory = ResMedS10Adapter().readCardInventory(root)
        assertNoUnknownLabels(inventory.sessions)
        assertPerNightStructure(inventory.sessions)
        printCounts(inventory)
    }

    /* 未识别标签总数必须为 0;不为 0 时按(种类, 标签)去重打印,再失败 */
    private fun assertNoUnknownLabels(sessions: List<SessionInventory>) {
        val unknown = sessions.flatMap { it.unknownLabels }
        if (unknown.isEmpty()) {
            return
        }
        unknown
            .map { "${it.kind}=${it.label}" }
            .distinct()
            .forEach { println("  未识别标签:$it") }
        check(false) { "未识别标签共 ${unknown.size} 个,去重明细见上方输出" }
    }

    /* 逐夜结构断言:夜清单非空,文件日期目录、来源路径归属、非 STR 夜的汇总、压力上下限次序 */
    private fun assertPerNightStructure(sessions: List<SessionInventory>) {
        check(sessions.isNotEmpty()) { "治疗夜清单为空" }
        sessions.forEachIndexed { index, session ->
            assertFileDateDir(index, session)
            assertSourcePathsInsideFiles(index, session)
            assertSummaryPresent(index, session)
            assertPressureRangeOrdered(index, session)
        }
    }

    /* 路径里 DATALOG/ 之后那段目录名等于该夜治疗日的 yyyyMMdd;根目录 STR.edf 无日期目录,不参与 */
    private fun assertFileDateDir(index: Int, session: SessionInventory) {
        val expected = session.session.sessionDate.format(DATE_DIR)
        session.files.forEach { file ->
            if (!file.path.contains(DATALOG_PREFIX)) {
                return@forEach
            }
            val dir = file.path.substringAfter(DATALOG_PREFIX).substringBefore('/')
            check(dir == expected) { "夜 $index 文件 ${file.path} 的日期目录 $dir 与治疗日目录 $expected 不一致" }
        }
    }

    /* 该夜趋势与事件的来源路径都必须落在该夜文件路径集合里 */
    private fun assertSourcePathsInsideFiles(index: Int, session: SessionInventory) {
        val paths = session.files.map { it.path }.toSet()
        session.trends.forEach { series ->
            check(series.sourcePath in paths) { "夜 $index 趋势来源 ${series.sourcePath} 不在该夜文件清单里" }
        }
        session.events.forEach { event ->
            check(event.sourcePath in paths) { "夜 $index 事件来源 ${event.sourcePath} 不在该夜文件清单里" }
        }
    }

    /* 有非 STR 文件的夜必须有带取值的每夜汇总;适配层对任何一夜都给出汇总对象,只判非空恒成立 */
    private fun assertSummaryPresent(index: Int, session: SessionInventory) {
        val hasDataFile = session.files.any { it.kind != FileKind.STR }
        if (hasDataFile) {
            val summary = session.summary
            check(summary?.maskOnMinutes != null || summary?.ahi != null) { "夜 $index 有非 STR 文件但汇总没有取值" }
        }
    }

    /* 处方压力下限不大于上限;失败消息只带夜下标,不带数值 */
    private fun assertPressureRangeOrdered(index: Int, session: SessionInventory) {
        val min = session.settings?.minPressure
        val max = session.settings?.maxPressure
        if (min != null && max != null && min > max) {
            check(false) { "夜 $index 处方压力下限大于上限" }
        }
    }

    /* 汇总打印全卡计数,与首轮普查结果做一次性人工比对 */
    private fun printCounts(inventory: CardInventory) {
        val fileKinds = TreeMap<String, Int>()
        val eventTypes = TreeMap<String, Int>()
        var zeroRecordFiles = 0
        var trendSeries = 0
        var settingsNights = 0
        inventory.sessions.forEach { session ->
            session.files.forEach { file ->
                fileKinds.merge(file.kind.name, 1, Int::plus)
                if (file.recordCount == 0) {
                    zeroRecordFiles += 1
                }
            }
            session.events.forEach { event -> eventTypes.merge(event.type.name, 1, Int::plus) }
            trendSeries += session.trends.size
            if (session.settings != null) {
                settingsNights += 1
            }
        }
        println(
            "真实卡验证:治疗夜 ${inventory.sessions.size} 夜," +
                "闲置治疗日 ${inventory.idleSessionDates.size} 日,有治疗设置的夜 $settingsNights 夜",
        )
        println("趋势序列共 $trendSeries 条")
        println("按文件类型:$fileKinds")
        println("零记录文件 $zeroRecordFiles 个")
        println("按事件类型:$eventTypes")
    }

    private companion object {
        /* DATALOG 目录名与文件名时间戳的日期格式(格式事实底册第 2 节) */
        val DATE_DIR: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")

        const val DATALOG_PREFIX = "DATALOG/"
    }
}
