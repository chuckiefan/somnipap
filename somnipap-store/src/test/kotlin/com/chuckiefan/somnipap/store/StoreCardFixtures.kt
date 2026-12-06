package com.chuckiefan.somnipap.store

import com.chuckiefan.somnipap.core.device.DeviceInfo
import com.chuckiefan.somnipap.core.event.RespiratoryEvent
import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.ParsedFile
import com.chuckiefan.somnipap.core.inventory.SessionInventory
import com.chuckiefan.somnipap.core.inventory.TherapySession
import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.core.summary.SessionSummary
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.core.trend.TrendSeries
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * store 测试共用的合成清单与卡文件:内容随意(导入管道只做哈希与归档),
 * 数值带夜序号便于断言;路径形态与合成 SD 卡命名一致。
 * 序列只装描述,样本值进夹具样本表,经 [sampleLoader] 按 (来源路径, 通道) 查表取回。
 */
object StoreCardFixtures {
    const val SERIAL = "SN-001"

    /* 夹具样本表:(来源路径, 通道) → 样本序列;样本值只经本表登记与取回 */
    private val sampleTable = HashMap<Pair<String, TrendChannel>, List<Double?>>()

    /** 夹具样本加载函数:按 (来源路径, 通道) 查表返回;表里没有的序列读出空 */
    fun sampleLoader(series: TrendSeries): List<Double?> = sampleTable[series.sourcePath to series.channel] ?: emptyList()

    /** 登记一份序列的样本值,供 [sampleLoader] 按序列的来源路径与通道取回(自定义清单用) */
    fun registerSamples(series: TrendSeries, samples: List<Double?>) {
        sampleTable[series.sourcePath to series.channel] = samples
    }

    fun firstNight(): LocalDate = LocalDate.of(2026, 11, 30)

    /** 在卡目录写出 nights 夜的文件 */
    fun writeCardFiles(cardRoot: Path, nights: Int) {
        Files.createDirectories(cardRoot)
        Files.write(cardRoot.resolve("STR.edf"), "STR-content".toByteArray())
        (0 until nights).forEach { n ->
            val date = firstNight().plusDays(n.toLong())
            writeCardFile(cardRoot, pldPath(date), "PLD-$n")
            writeCardFile(cardRoot, evePath(date), "EVE-$n")
            Files.write(cardRoot.resolve(pldPath(date).replace(".edf", ".crc")), "crc".toByteArray())
        }
    }

    /** 追加一份次日早间的 PLD 文件(正午之前,归属第一夜) */
    fun writeMorningPld(cardRoot: Path) {
        writeCardFile(cardRoot, morningPldPath(firstNight()), "PLD-morning")
    }

    /** 全卡清单:nights 夜,按 [InventoryOptions] 调整第一夜形态 */
    fun inventoryOf(nights: Int, options: InventoryOptions = InventoryOptions()): CardInventory {
        val sessions =
            (0 until nights).map { n ->
                val date = firstNight().plusDays(n.toLong())
                sessionOf(
                    date,
                    n,
                    NightOptions(
                        withoutPld = options.withoutFirstNightPld && n == 0,
                        withMorningPld = options.withMorningPld && n == 0,
                        unknownLabel = options.unknownLabel.takeIf { n == 0 },
                    ),
                )
            }
        return CardInventory(DeviceInfo(SERIAL, "ResMed"), sessions, emptyList())
    }

    fun pldPath(date: LocalDate): String = "DATALOG/${date.toPlainDateDir()}/${date}_213005_PLD.edf"

    fun evePath(date: LocalDate): String = "DATALOG/${date.toPlainDateDir()}/${date}_213005_EVE.edf"

    fun morningPldPath(date: LocalDate): String = "DATALOG/${date.plusDays(1).toPlainDateDir()}/${date.plusDays(1)}_091500_PLD.edf"

    fun fileName(relativePath: String): String = relativePath.substringAfterLast('/')

    /* 单文件写出(自动建目录) */
    private fun writeCardFile(cardRoot: Path, relativePath: String, content: String) {
        val path = cardRoot.resolve(relativePath)
        Files.createDirectories(path.toAbsolutePath().parent)
        Files.write(path, content.toByteArray())
    }

    /* 单夜清单 */
    private fun sessionOf(date: LocalDate, nightIndex: Int, options: NightOptions): SessionInventory {
        val nightStart = date.atTime(21, 30, 5)
        val files = ArrayList<ParsedFile>()
        val trends = ArrayList<TrendSeries>()
        if (!options.withoutPld) {
            files += ParsedFile(pldPath(date), FileKind.PLD, nightStart, 6, true)
            trends += pldTrends(pldPath(date), nightStart)
        }
        if (options.withMorningPld) {
            val morning = date.plusDays(1).atTime(9, 15, 0)
            files += ParsedFile(morningPldPath(date), FileKind.PLD, morning, 3, false)
            trends += registered(TrendSeries(TrendChannel.LEAK, morning, 2.0, 3, morningPldPath(date)), listOf(50.0, 51.0, 52.0))
        }
        files += ParsedFile(evePath(date), FileKind.EVE, nightStart, 2, true)
        val labels = listOfNotNull(options.unknownLabel)
        return SessionInventory(
            session = TherapySession(date),
            files = files,
            summary = summaryOf(nightIndex),
            settings = null,
            trends = trends,
            events = eventsOf(evePath(date), nightStart),
            unknownLabels = labels,
        )
    }

    /* PLD 通道序列:漏气、治疗压力、面罩压力(来源路径为所属文件,样本值登记进样本表) */
    private fun pldTrends(pldPath: String, nightStart: LocalDateTime): List<TrendSeries> = listOf(
        registered(TrendSeries(TrendChannel.LEAK, nightStart, 2.0, 6, pldPath), (0 until 6).map { 10.0 + it }),
        registered(TrendSeries(TrendChannel.THERAPY_PRESSURE, nightStart, 2.0, 6, pldPath), (0 until 6).map { 8.0 + it }),
        registered(TrendSeries(TrendChannel.MASK_PRESSURE, nightStart, 2.0, 6, pldPath), (0 until 6).map { 40.0 + it }),
    )

    /* 序列的样本值登记进样本表;描述只带样本数与来源路径 */
    private fun registered(series: TrendSeries, samples: List<Double>): TrendSeries {
        registerSamples(series, samples)
        return series
    }

    /* 事件两条:阻塞型一小时后,低通气两小时后(来源路径为所属标注文件) */
    private fun eventsOf(evePath: String, nightStart: LocalDateTime): List<RespiratoryEvent> = listOf(
        RespiratoryEvent(RespiratoryEventType.OBSTRUCTIVE_APNEA, nightStart.plusHours(1), 15.0, evePath),
        RespiratoryEvent(RespiratoryEventType.HYPOPNEA, nightStart.plusHours(2), 10.0, evePath),
    )

    /* 单夜汇总:夜序号进入数值便于断言 */
    private fun summaryOf(nightIndex: Int): SessionSummary = SessionSummary(
        ahi = 4.5 + nightIndex,
        ai = 1.0,
        hi = 3.5,
        leakMedian = 0.2,
        leak95p = 0.3,
        leakMax = 0.5,
        pressureMedian = 8.0,
        pressure95p = 9.0,
        pressureMax = 10.0,
        tidalVolumeMedian = 450.0,
        minuteVentilationMedian = 6.0,
        maskOnMinutes = 420.0 + nightIndex,
    )

    private fun LocalDate.toPlainDateDir(): String = toString().replace("-", "")

    /* 清单级选项(第一夜的形态调整) */
    data class InventoryOptions(
        val withoutFirstNightPld: Boolean = false,
        val withMorningPld: Boolean = false,
        val unknownLabel: UnknownLabel? = null,
    )

    /* 单夜装配选项 */
    private data class NightOptions(
        val withoutPld: Boolean = false,
        val withMorningPld: Boolean = false,
        val unknownLabel: UnknownLabel? = null,
    )
}
