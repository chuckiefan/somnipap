package com.chuckiefan.somnipap.resmed.biz.manager

import com.chuckiefan.somnipap.core.device.DeviceInfo
import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.ParsedFile
import com.chuckiefan.somnipap.core.inventory.SessionInventory
import com.chuckiefan.somnipap.core.inventory.TherapySession
import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException
import com.chuckiefan.somnipap.resmed.biz.NoonSplit
import com.chuckiefan.somnipap.resmed.biz.action.AssembleSummaryAction
import com.chuckiefan.somnipap.resmed.biz.action.ParseAnnotationAction
import com.chuckiefan.somnipap.resmed.biz.action.ParseStrAction
import com.chuckiefan.somnipap.resmed.biz.action.ParseTrendAction
import com.chuckiefan.somnipap.resmed.biz.action.SdCardScanAction
import com.chuckiefan.somnipap.resmed.biz.bo.DailySummaryBo
import com.chuckiefan.somnipap.resmed.biz.bo.FileStampBo
import com.chuckiefan.somnipap.resmed.biz.bo.ScanResultBo
import com.chuckiefan.somnipap.resmed.biz.bo.ScannedFileBo
import com.chuckiefan.somnipap.resmed.biz.bo.ScannedStrFileBo
import com.chuckiefan.somnipap.resmed.biz.bo.SessionDayBo
import com.chuckiefan.somnipap.resmed.biz.exceptions.StrReadException
import com.chuckiefan.somnipap.resmed.biz.param.ParseInputParam
import com.chuckiefan.somnipap.resmed.biz.wrapper.SdCardFileWrapper
import java.nio.file.Path
import java.time.LocalDate

/**
 * 全卡装配:扫描、逐文件解析、按治疗日归组,产出全卡解析清单。
 * 每夜的文件清单含 STR.edf 对应项(该夜汇总的来源文件,记录数为该夜 1 条);
 * 品牌名由调用方(适配器)传入,manager 只面向序列号与清单。
 */
class CardInventoryManager {
    /** 全卡解析清单;卡上没有可识别的 STR 时返回 null */
    fun buildInventory(cardRoot: Path, brand: String): CardInventory? {
        val scan = scan(cardRoot)
        val str = readStr(cardRoot, scan.strFile) ?: return null
        val days = accumulateDays(cardRoot, scan, str.days)
        val sessions = days.map { (date, day) -> day.toSessionInventory(date) }.sortedBy { it.session.sessionDate }
        return CardInventory(DeviceInfo(str.serial, brand), sessions, scan.skippedFiles)
    }

    /** 设备识别:STR.edf 的录制附加字段内嵌 SRN 序列号(格式事实底册第 3 节) */
    fun detectDevice(cardRoot: Path, brand: String): DeviceInfo? {
        val scan = scan(cardRoot)
        val strFile = scan.strFile ?: return null
        return try {
            EdfFileReader.open(cardRoot.resolve(strFile.relativePath)).use { reader ->
                serialOf(reader.header.recording, reader.header.recordingAdditional)
                    ?.let { DeviceInfo(it, brand) }
            }
        } catch (_: EdfReadException) {
            /* STR 打不开(损坏或非 EDF)时按未识别处理 */
            null
        }
    }

    private fun scan(cardRoot: Path) = SdCardScanAction(SdCardFileWrapper(cardRoot)).scan()

    /* STR:序列号与逐日指标;卡上没有 STR 时返回 null,存在但损坏或缺序列号时抛 StrReadException(区别于"未识别的卡") */
    private fun readStr(cardRoot: Path, strFile: ScannedStrFileBo?): StrParseResult? {
        if (strFile == null) {
            return null
        }
        try {
            EdfFileReader.open(cardRoot.resolve(strFile.relativePath)).use { reader ->
                val serial =
                    serialOf(reader.header.recording, reader.header.recordingAdditional)
                        ?: throw StrReadException("STR.edf 缺少序列号(SRN)字段,无法确认识别")
                return StrParseResult(serial, ParseStrAction().parse(reader, strFile.relativePath))
            }
        } catch (e: EdfReadException) {
            throw StrReadException("STR.edf 无法解析(损坏或非 EDF 结构): ${e.message}", e)
        }
    }

    /* 逐文件解析并按治疗日归组;分夜文件经正午切分归属,STR 记录日按其起始时刻 */
    private fun accumulateDays(cardRoot: Path, scan: ScanResultBo, strDays: List<DailySummaryBo>): Map<LocalDate, SessionDayBo> {
        val days = LinkedHashMap<LocalDate, SessionDayBo>()
        scan.dataFiles.forEach { file ->
            val day = days.getOrPut(NoonSplit.sessionDateOf(file.stamp.startedAt)) { SessionDayBo() }
            day.recordCounts[file.relativePath] = parseInto(cardRoot, file, day)
            day.files += file
        }
        strDays.forEach { record ->
            val day = days.getOrPut(record.sessionDate) { SessionDayBo() }
            day.metrics = record.metrics
            day.unknowns += record.unknownLabels
            val strFile = scan.strFile
            if (strFile != null) {
                /* 该夜对应的 STR 记录为 1 条 */
                day.recordCounts[strFile.relativePath] = 1
                day.files += ScannedFileBo(strFile.relativePath, FileStampBo(record.recordStartedAt, FileKind.STR), strFile.crcPresent)
            }
        }
        return days
    }

    /* 单个分夜文件解析进所属日:标注类走事件映射,其余走通道映射;返回该文件的记录数 */
    private fun parseInto(cardRoot: Path, file: ScannedFileBo, day: SessionDayBo): Int =
        EdfFileReader.open(cardRoot.resolve(file.relativePath)).use { reader ->
            val input = ParseInputParam(reader, file.relativePath, file.stamp.startedAt)
            if (file.stamp.kind == FileKind.EVE || file.stamp.kind == FileKind.CSL) {
                val result = ParseAnnotationAction().parse(input)
                day.events += result.events
                day.unknowns += result.unknownLabels
            } else {
                val result = ParseTrendAction().parse(input)
                day.trends += result.trends
                day.unknowns += result.unknownLabels
            }
            reader.header.recordCount.toInt()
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

    private fun SessionDayBo.toSessionInventory(date: LocalDate): SessionInventory = SessionInventory(
        session = TherapySession(date),
        files =
        files.map {
            ParsedFile(it.relativePath, it.stamp.kind, it.stamp.startedAt, recordCounts[it.relativePath] ?: 1, it.crcPresent)
        },
        summary = AssembleSummaryAction().assemble(metrics),
        settings = null,
        trends = trends.toList(),
        events = events.toList(),
        unknownLabels = unknowns.toList(),
    )

    private companion object {
        val SERIAL_PATTERN = Regex("SRN=([^\\s]+)")
    }
}

/** STR 文件的解析产出:序列号与逐日汇总 */
private data class StrParseResult(val serial: String, val days: List<DailySummaryBo>)
