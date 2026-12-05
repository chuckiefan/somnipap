package com.chuckiefan.somnipap.resmed.biz.manager

import com.chuckiefan.somnipap.core.device.DeviceInfo
import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.ParsedFile
import com.chuckiefan.somnipap.core.inventory.SessionInventory
import com.chuckiefan.somnipap.core.inventory.TherapySession
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException
import com.chuckiefan.somnipap.resmed.biz.HeaderStart
import com.chuckiefan.somnipap.resmed.biz.NoonSplit
import com.chuckiefan.somnipap.resmed.biz.action.AssembleSummaryAction
import com.chuckiefan.somnipap.resmed.biz.action.ParseAnnotationAction
import com.chuckiefan.somnipap.resmed.biz.action.ParseStrAction
import com.chuckiefan.somnipap.resmed.biz.action.ParseTrendAction
import com.chuckiefan.somnipap.resmed.biz.action.SdCardScanAction
import com.chuckiefan.somnipap.resmed.biz.bo.AccumulatedDaysBo
import com.chuckiefan.somnipap.resmed.biz.bo.DailySummaryBo
import com.chuckiefan.somnipap.resmed.biz.bo.FileStampBo
import com.chuckiefan.somnipap.resmed.biz.bo.ScanResultBo
import com.chuckiefan.somnipap.resmed.biz.bo.ScannedFileBo
import com.chuckiefan.somnipap.resmed.biz.bo.ScannedStrFileBo
import com.chuckiefan.somnipap.resmed.biz.bo.SessionDayBo
import com.chuckiefan.somnipap.resmed.biz.bo.StrParseResultBo
import com.chuckiefan.somnipap.resmed.biz.exceptions.StrReadException
import com.chuckiefan.somnipap.resmed.biz.param.ParseInputParam
import com.chuckiefan.somnipap.resmed.biz.wrapper.SdCardFileWrapper
import java.nio.file.Path
import java.time.LocalDate

/**
 * 全卡装配:扫描、逐文件解析、按治疗日归组,产出全卡解析清单。
 * 每夜的文件清单含 STR.edf 对应项(该夜汇总的来源文件,记录数为该夜 1 条);
 * 无数据文件且无使用时长的治疗日不成夜,日期进闲置清单;
 * 品牌名由调用方(适配器)传入,manager 只面向序列号与清单。
 */
class CardInventoryManager {
    /** 全卡解析清单;卡上没有可识别的 STR 时返回 null */
    fun buildInventory(cardRoot: Path, brand: String): CardInventory? {
        val scan = scan(cardRoot)
        val str = readStr(cardRoot, scan.strFile) ?: return null
        val accumulated = accumulateDays(cardRoot, scan, str.days)
        val sessions = accumulated.days.map { (date, day) -> day.toSessionInventory(date) }.sortedBy { it.session.sessionDate }
        /* 闲置治疗日显式排序保证升序,不依赖 STR 记录顺序 */
        return CardInventory(DeviceInfo(str.serial, brand), sessions, scan.skippedFiles, accumulated.idleDates.sorted())
    }

    /** 设备识别:STR.edf 的录制附加字段内嵌 SRN 序列号(格式事实底册第 3 节)。
     *  卡上没有 STR 时返回 null(卡不属于本系列);STR 存在但打不开或缺序列号时抛 StrReadException */
    fun detectDevice(cardRoot: Path, brand: String): DeviceInfo? {
        val scan = scan(cardRoot)
        val strFile = scan.strFile ?: return null
        val serial = withStrReader(cardRoot, strFile) { reader -> serialOf(reader) } ?: throw StrReadException(MISSING_SERIAL)
        return DeviceInfo(serial, brand)
    }

    private fun scan(cardRoot: Path) = SdCardScanAction(SdCardFileWrapper(cardRoot)).scan()

    /* STR:序列号与逐日指标;卡上没有 STR 时返回 null,存在但打不开或缺序列号时抛 StrReadException(区别于"未识别的卡") */
    private fun readStr(cardRoot: Path, strFile: ScannedStrFileBo?): StrParseResultBo? {
        val target = strFile ?: return null
        return withStrReader(cardRoot, target) { reader ->
            val serial = serialOf(reader) ?: throw StrReadException(MISSING_SERIAL)
            StrParseResultBo(serial, ParseStrAction().parse(reader, target.relativePath))
        }
    }

    /* 打开 STR 交给 block;STR 存在但打不开(损坏或非 EDF 结构)时抛 StrReadException */
    private fun <T> withStrReader(cardRoot: Path, strFile: ScannedStrFileBo, block: (EdfFileReader) -> T): T? = try {
        EdfFileReader.open(cardRoot.resolve(strFile.relativePath)).use(block)
    } catch (e: EdfReadException) {
        throw StrReadException("STR.edf 无法解析(损坏或非 EDF 结构): ${e.message?.trim()}", e)
    }

    /* STR 头里的序列号 */
    private fun serialOf(reader: EdfFileReader): String? = serialOf(reader.header.recording, reader.header.recordingAdditional)

    /* 逐文件解析并按治疗日归组 */
    private fun accumulateDays(cardRoot: Path, scan: ScanResultBo, strDays: List<DailySummaryBo>): AccumulatedDaysBo {
        val accumulator = DayAccumulator(cardRoot, scan.strFile)
        scan.dataFiles.forEach { file -> accumulator.addDataFile(file) }
        strDays.forEach { record -> accumulator.addStrRecord(record) }
        return AccumulatedDaysBo(accumulator.days, accumulator.idleDates)
    }

    /* 录制原文与 EDF+ 附加字段中提取 SRN 序列号 */
    private fun serialOf(vararg fields: String): String? {
        fields.forEach { field ->
            val match = SERIAL_PATTERN.find(field)
            if (match != null) {
                return match.groupValues[1]
            }
        }
        return null
    }

    /* 单日装配累积转会话清单 */
    private fun SessionDayBo.toSessionInventory(date: LocalDate): SessionInventory = SessionInventory(
        session = TherapySession(date),
        files =
        files.map {
            ParsedFile(it.relativePath, it.stamp.kind, it.stamp.startedAt, recordCounts[it.relativePath] ?: 1, it.crcPresent)
        },
        summary = AssembleSummaryAction().assemble(metrics),
        settings = settings,
        trends = trends.toList(),
        events = events.toList(),
        unknownLabels = unknowns.toList(),
    )

    /* 逐日装配器:分夜文件按正午切分归日,STR 记录按记录日期归日;
     * 无数据文件且无使用时长的治疗日不成夜,日期记入闲置清单 */
    private class DayAccumulator(private val cardRoot: Path, private val strFile: ScannedStrFileBo?) {
        /** 治疗日 → 该日的装配累积 */
        val days: MutableMap<LocalDate, SessionDayBo> = LinkedHashMap()

        /** 未成夜的闲置治疗日(按 STR 记录顺序累积;升序由组装清单时的显式排序保证) */
        val idleDates: MutableList<LocalDate> = ArrayList()

        /* 分夜数据文件解析进所属日 */
        fun addDataFile(file: ScannedFileBo) {
            val day = days.getOrPut(NoonSplit.sessionDateOf(file.stamp.startedAt)) { SessionDayBo() }
            day.recordCounts[file.relativePath] = parseInto(cardRoot, file, day)
            day.files += file
        }

        /* 单条 STR 记录的归组:成夜挂指标、治疗设置与 STR 文件条目;不成夜记闲置 */
        fun addStrRecord(record: DailySummaryBo) {
            if (!days.containsKey(record.sessionDate) && !isUsedNight(record)) {
                idleDates += record.sessionDate
                return
            }
            attachStrRecord(record)
        }

        /* 该记录是否具备大于 0 的使用时长 */
        private fun isUsedNight(record: DailySummaryBo): Boolean {
            val minutes = record.metrics[SummaryMetric.MASK_ON_MINUTES]
            return minutes != null && minutes > 0.0
        }

        /* 记录挂到所属日 */
        private fun attachStrRecord(record: DailySummaryBo) {
            val day = days.getOrPut(record.sessionDate) { SessionDayBo() }
            day.metrics = record.metrics
            day.settings = record.settings
            day.unknowns += record.unknownLabels
            val str = strFile ?: return
            /* 该夜对应的 STR 记录为 1 条 */
            day.recordCounts[str.relativePath] = 1
            day.files += ScannedFileBo(str.relativePath, FileStampBo(record.recordStartedAt, FileKind.STR), str.crcPresent)
        }
    }

    private companion object {
        const val MISSING_SERIAL = "STR.edf 缺少序列号(SRN)字段,无法确认识别"

        val SERIAL_PATTERN = Regex("SRN=([^\\s]+)")

        /* 单个分夜文件解析进所属日:标注类走事件映射,其余走趋势映射;返回该文件的记录数 */
        private fun parseInto(cardRoot: Path, file: ScannedFileBo, day: SessionDayBo): Int =
            EdfFileReader.open(cardRoot.resolve(file.relativePath)).use { reader ->
                val input = ParseInputParam(reader, file.relativePath, HeaderStart.localDateTimeOf(reader.header.startAt), file.stamp.kind)
                parseByKind(input, day)
                reader.header.recordCount.toInt()
            }

        /* 按文件类型分派解析 */
        private fun parseByKind(input: ParseInputParam, day: SessionDayBo) {
            if (input.kind == FileKind.EVE || input.kind == FileKind.CSL) {
                val result = ParseAnnotationAction().parse(input)
                day.events += result.events
                day.unknowns += result.unknownLabels
                return
            }
            val result = ParseTrendAction().parse(input)
            day.trends += result.trends
            day.unknowns += result.unknownLabels
        }
    }
}
