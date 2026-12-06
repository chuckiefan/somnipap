package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.edf.api.model.EdfFileType
import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 按真实形态合成卡夹具的自测:目录布局、STR 与各数据文件的头部形态、选项开关,
 * 以及未使用治疗日的 -1 记录;数值断言一律经由 [S10SyntheticCard] 的期望值函数。
 */
class S10SyntheticCardTest {
    @TempDir
    lateinit var tempDir: Path

    /* 分段相对治疗日的天数偏移与文件名时刻(目录名仍用治疗日) */
    private enum class SegmentTime(val dayOffset: Long, val time: LocalTime) {
        FIRST(0L, LocalTime.of(21, 30, 5)),
        SECOND(1L, LocalTime.of(8, 15, 0)),
        EMPTY(1L, LocalTime.of(9, 0, 0)),
        MORNING(1L, LocalTime.of(9, 15, 0)),
    }

    /* 卡内文件槽位:夜序号、分段与类型 */
    private data class Slot(val night: Int, val segment: SegmentTime, val type: String)

    @Test
    fun `合成卡按真实布局写出`() {
        S10SyntheticCard.writeCard(tempDir, standardOptions())

        assertThat(tempDir.resolve(STR_EDF)).exists()
        /* 真实卡上没有 STR.crc */
        assertThat(tempDir.resolve(STR_CRC)).doesNotExist()
        assertThat(tempDir.resolve(SETTINGS_DIR)).isDirectory
        assertThat(tempDir.resolve(IDENTIFICATION_FILE)).exists()
        assertThat(tempDir.resolve(JOURNAL_FILE)).exists()
        (0 until NIGHTS).forEach { n -> assertNightLayout(tempDir, n) }
    }

    @Test
    fun `STR 的形态与真实卡一致`() {
        S10SyntheticCard.writeCard(tempDir, standardOptions())

        EdfFileReader.open(tempDir.resolve(STR_EDF)).use { reader ->
            assertThat(reader.header.fileType).isEqualTo(EdfFileType.EDF)
            assertThat(reader.header.reserved).isEqualTo(RESERVED_PLAIN_EDF)
            assertThat(reader.header.recordCount).isEqualTo(RECORD_COUNT.toLong())
            assertThat(reader.header.recordDurationSeconds).isEqualTo(STR_RECORD_DURATION_SECONDS)
            assertThat(reader.signals).hasSize(STR_SIGNAL_COUNT)
            assertThat(reader.signals[TEMP_SIGNAL_INDEX].physicalUnit).isEqualTo(DEGREE_CELSIUS)
            assertThat(reader.signals[MASK_ON_SIGNAL_INDEX].samplesPerRecord).isEqualTo(MASK_SUMMARY_SAMPLES)
            assertThat(reader.header.recording).contains(SERIAL_SEGMENT_PREFIX + S10SyntheticCard.SERIAL)
            /* 治疗压力三元组锁在 TgtIPAP.*(标签目录的 PRESSURE 汇总信号),MaskPress.50 保持量程下限 */
            assertThat(reader.readRecord(TGT_IPAP_50_SIGNAL_INDEX, FIRST_USED_RECORD)[0])
                .isCloseTo(S10SyntheticCard.pressureMedian(0), within(WITHIN))
            assertThat(reader.readRecord(TGT_IPAP_95_SIGNAL_INDEX, FIRST_USED_RECORD)[0])
                .isCloseTo(S10SyntheticCard.pressure95p(0), within(WITHIN))
            assertThat(reader.readRecord(TGT_IPAP_MAX_SIGNAL_INDEX, FIRST_USED_RECORD)[0])
                .isCloseTo(S10SyntheticCard.pressureMax(0), within(WITHIN))
            assertThat(reader.readRecord(MASK_PRESS_50_SIGNAL_INDEX, FIRST_USED_RECORD)[0]).isEqualTo(0.0)
        }
    }

    @Test
    fun `PLD 的形态与真实卡一致`() {
        S10SyntheticCard.writeCard(tempDir, standardOptions())

        EdfFileReader.open(Slot(0, SegmentTime.FIRST, TYPE_PLD).edfIn(tempDir)).use { reader ->
            assertThat(reader.signals.map { it.label }).containsExactly(*PLD_LABELS)
            assertThat(reader.header.recordDurationSeconds).isEqualTo(DATA_RECORD_DURATION_SECONDS)
            assertThat(reader.header.recordCount).isEqualTo(PLD_RECORDS_FIRST.toLong())
            assertThat(reader.signals.subList(0, THERAPY_SIGNAL_COUNT))
                .allSatisfy { assertThat(it.samplesPerRecord).isEqualTo(PLD_SAMPLES_PER_RECORD) }
            assertThat(reader.signals[PLD_CRC_SIGNAL_INDEX].samplesPerRecord).isEqualTo(1)
        }
    }

    @Test
    fun `BRP 与 SAD 的形态与真实卡一致`() {
        S10SyntheticCard.writeCard(tempDir, standardOptions())

        EdfFileReader.open(Slot(0, SegmentTime.FIRST, TYPE_BRP).edfIn(tempDir)).use { reader ->
            assertThat(reader.signals.map { it.label }).containsExactly(*BRP_LABELS)
            assertThat(reader.signals.subList(0, HIGH_RATE_SIGNAL_COUNT))
                .allSatisfy { assertThat(it.samplesPerRecord).isEqualTo(BRP_SAMPLES_PER_RECORD) }
            assertThat(reader.signals[TAIL_CRC_SIGNAL_INDEX].samplesPerRecord).isEqualTo(1)
        }
        EdfFileReader.open(Slot(0, SegmentTime.FIRST, TYPE_SAD).edfIn(tempDir)).use { reader ->
            assertThat(reader.signals.map { it.label }).containsExactly(*SAD_LABELS)
            assertThat(reader.signals.subList(0, HIGH_RATE_SIGNAL_COUNT))
                .allSatisfy { assertThat(it.samplesPerRecord).isEqualTo(SAD_SAMPLES_PER_RECORD) }
            assertThat(reader.signals[TAIL_CRC_SIGNAL_INDEX].samplesPerRecord).isEqualTo(1)
        }
    }

    @Test
    fun `标注文件的形态与真实卡一致`() {
        S10SyntheticCard.writeCard(tempDir, standardOptions())

        EdfFileReader.open(Slot(0, SegmentTime.FIRST, TYPE_EVE).edfIn(tempDir)).use { reader ->
            assertThat(reader.header.fileType).isEqualTo(EdfFileType.EDF_PLUS)
            assertThat(reader.header.recordDurationSeconds).isEqualTo(ANNOTATION_RECORD_DURATION_SECONDS)
            assertThat(reader.header.recordCount).isEqualTo(EVE_RECORDS_FIRST.toLong())
            /* 读取层把 EDF+ 标注通道剔除出数据信号清单,数据信号只剩末位的 Crc16 */
            assertThat(reader.signals.map { it.label }).containsExactly(LABEL_CRC16)
            assertThat(reader.annotations.map { it.text })
                .containsExactly("Recording starts", "Obstructive Apnea", "Hypopnea", "Apnea")
            (0 until EVE_RECORDS_FIRST).forEach { r ->
                assertThat(reader.readRecord(SOLE_DATA_SIGNAL_INDEX, r.toLong())[0]).isEqualTo(r.toDouble())
            }
        }
    }

    @Test
    fun `空段文件只有文件头`() {
        S10SyntheticCard.writeCard(tempDir, standardOptions())

        val path = Slot(0, SegmentTime.EMPTY, TYPE_PLD).edfIn(tempDir)
        EdfFileReader.open(path).use { reader ->
            assertThat(reader.header.recordCount).isEqualTo(0)
        }
        /* 主头 256 字节 + 10 个信号子头各 256 字节 */
        assertThat(Files.size(path)).isEqualTo(HEADER_ONLY_FILE_BYTES)
    }

    @Test
    fun `选项各就各位`() {
        assertUnknownSignalAppendsBeforeCrc()
        assertUnknownStrSignalAppendsLast()
        assertMissingCrcOnFirstNight()
        assertMorningPldJoinsFirstNightDir()
        assertHeaderOffsetShiftsStartAt()
    }

    /* 未识别信号插在每个 PLD 的 Crc16 之前 */
    private fun assertUnknownSignalAppendsBeforeCrc() {
        val card = cardDir("unknown-signal")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(unknownSignalLabel = UNKNOWN_SIGNAL_LABEL))

        EdfFileReader.open(Slot(0, SegmentTime.FIRST, TYPE_PLD).edfIn(card)).use { reader ->
            assertThat(reader.signals).hasSize(PLD_SIGNAL_COUNT_WITH_UNKNOWN)
            assertThat(reader.signals[UNKNOWN_SIGNAL_INDEX].label).isEqualTo(UNKNOWN_SIGNAL_LABEL)
            assertThat(reader.signals[CRC_SIGNAL_INDEX_WITH_UNKNOWN].label).isEqualTo(LABEL_CRC16)
        }
    }

    /* 未识别信号追加为 STR 的第 81 个信号 */
    private fun assertUnknownStrSignalAppendsLast() {
        val card = cardDir("unknown-str-signal")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(unknownStrSignalLabel = UNKNOWN_SIGNAL_LABEL))

        EdfFileReader.open(card.resolve(STR_EDF)).use { reader ->
            assertThat(reader.signals).hasSize(STR_SIGNAL_COUNT + 1)
            assertThat(reader.signals[STR_SIGNAL_COUNT].label).isEqualTo(UNKNOWN_SIGNAL_LABEL)
        }
    }

    /* 第一夜第一段 PLD 缺 .crc,其余 .crc 照常 */
    private fun assertMissingCrcOnFirstNight() {
        val card = cardDir("missing-crc")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(missingCrcOnFirstNight = true))

        assertThat(Slot(0, SegmentTime.FIRST, TYPE_PLD).crcIn(card)).doesNotExist()
        assertThat(Slot(0, SegmentTime.SECOND, TYPE_PLD).crcIn(card)).exists()
    }

    /* 第一夜目录多出次日早晨时间戳的 PLD */
    private fun assertMorningPldJoinsFirstNightDir() {
        val card = cardDir("morning-pld")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(morningPldAfterFirstNight = true))

        assertThat(Slot(0, SegmentTime.MORNING, TYPE_PLD).edfIn(card)).exists()
        assertThat(edfCount(card.resolve(DATALOG_DIR).resolve(nightDirName(0)))).isEqualTo(DATA_FILES_PER_NIGHT + 1)
    }

    /* 头部起始时刻比文件名时间戳晚偏移秒 */
    private fun assertHeaderOffsetShiftsStartAt() {
        val card = cardDir("header-offset")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(headerOffsetSeconds = HEADER_OFFSET_SECONDS))

        val expected = LocalDateTime.of(
            S10SyntheticCard.sessionDateOf(0),
            SegmentTime.FIRST.time.plusSeconds(HEADER_OFFSET_SECONDS.toLong()),
        )
        EdfFileReader.open(Slot(0, SegmentTime.FIRST, TYPE_EVE).edfIn(card)).use { reader ->
            assertThat(reader.header.startAt.year).isEqualTo(expected.year)
            assertThat(reader.header.startAt.month).isEqualTo(expected.monthValue)
            assertThat(reader.header.startAt.day).isEqualTo(expected.dayOfMonth)
            assertThat(reader.header.startAt.hour).isEqualTo(expected.hour)
            assertThat(reader.header.startAt.minute).isEqualTo(expected.minute)
            assertThat(reader.header.startAt.second).isEqualTo(expected.second)
        }
    }

    @Test
    fun `无使用治疗日的记录全是 -1`() {
        S10SyntheticCard.writeCard(tempDir, standardOptions())

        EdfFileReader.open(tempDir.resolve(STR_EDF)).use { reader ->
            val idle = reader.readRecord(AHI_SIGNAL_INDEX, IDLE_RECORD_INDEX.toLong()).toList()
            assertThat(idle).allMatch { it.isNaN() }
            assertThat(reader.readRecord(HI_SIGNAL_INDEX, LAST_USED_RECORD_INDEX.toLong())[0])
                .isCloseTo(S10SyntheticCard.hi(1), within(WITHIN))
        }
    }

    /* 自测共用的选项:两夜加一天未使用 */
    private fun standardOptions(): S10SyntheticCard.Options = S10SyntheticCard.Options(nights = NIGHTS, idleDays = IDLE_DAYS)

    /* 每个选项场景独占一个卡目录 */
    private fun cardDir(name: String): Path = Files.createDirectory(tempDir.resolve(name))

    /* 每夜目录:11 个 .edf 与 11 个 .crc;文件名时间戳落在次日的文件同样算进治疗日目录 */
    private fun assertNightLayout(root: Path, n: Int) {
        val dir = root.resolve(DATALOG_DIR).resolve(nightDirName(n))
        assertThat(edfCount(dir)).isEqualTo(DATA_FILES_PER_NIGHT)
        assertThat(crcCount(dir)).isEqualTo(DATA_FILES_PER_NIGHT)
    }

    private fun nightDirName(n: Int): String = DIR_FORMAT.format(S10SyntheticCard.sessionDateOf(n))

    private fun edfCount(dir: Path): Int = suffixCount(dir, EDF_SUFFIX)

    private fun crcCount(dir: Path): Int = suffixCount(dir, CRC_SUFFIX)

    private fun suffixCount(dir: Path, suffix: String): Int = dir.toFile().list { _, name -> name.endsWith(suffix) }?.size ?: 0

    private fun Slot.edfIn(root: Path): Path = pathIn(root, EDF_SUFFIX)

    private fun Slot.crcIn(root: Path): Path = pathIn(root, CRC_SUFFIX)

    /* 数据文件路径:DATALOG/治疗日目录/时间戳_类型.后缀;目录名用治疗日,时间戳可落在次日 */
    private fun Slot.pathIn(root: Path, suffix: String): Path {
        val nightDay = S10SyntheticCard.sessionDateOf(night)
        val stampDay = nightDay.plusDays(segment.dayOffset)
        val dir = root.resolve(DATALOG_DIR).resolve(DIR_FORMAT.format(nightDay))
        val stamp = STAMP_FORMAT.format(LocalDateTime.of(stampDay, segment.time))
        return dir.resolve(stamp + "_" + type + suffix)
    }

    private companion object {
        const val STR_EDF = "STR.edf"
        const val STR_CRC = "STR.crc"
        const val SETTINGS_DIR = "SETTINGS"
        const val IDENTIFICATION_FILE = "Identification.tgt"
        const val JOURNAL_FILE = "Journal.dat"
        const val DATALOG_DIR = "DATALOG"
        const val EDF_SUFFIX = ".edf"
        const val CRC_SUFFIX = ".crc"
        const val TYPE_PLD = "PLD"
        const val TYPE_BRP = "BRP"
        const val TYPE_SAD = "SAD"
        const val TYPE_EVE = "EVE"
        const val LABEL_CRC16 = "Crc16"
        const val RESERVED_PLAIN_EDF = "EDF"
        const val DEGREE_CELSIUS = "°C"
        const val SERIAL_SEGMENT_PREFIX = "SRN="
        const val UNKNOWN_SIGNAL_LABEL = "Unknown Signal"

        const val NIGHTS = 2
        const val IDLE_DAYS = 1
        const val RECORD_COUNT = NIGHTS + IDLE_DAYS
        const val DATA_FILES_PER_NIGHT = 11
        const val STR_SIGNAL_COUNT = 80
        const val STR_RECORD_DURATION_SECONDS = 86400.0
        const val DATA_RECORD_DURATION_SECONDS = 60.0
        const val ANNOTATION_RECORD_DURATION_SECONDS = 0.0
        const val PLD_RECORDS_FIRST = 3
        const val EVE_RECORDS_FIRST = 4
        const val PLD_SAMPLES_PER_RECORD = 30
        const val BRP_SAMPLES_PER_RECORD = 1500
        const val SAD_SAMPLES_PER_RECORD = 60
        const val MASK_SUMMARY_SAMPLES = 10
        const val THERAPY_SIGNAL_COUNT = 9
        const val HIGH_RATE_SIGNAL_COUNT = 2
        const val PLD_SIGNAL_COUNT_WITH_UNKNOWN = 11
        const val UNKNOWN_SIGNAL_INDEX = 9
        const val CRC_SIGNAL_INDEX_WITH_UNKNOWN = 10
        const val PLD_CRC_SIGNAL_INDEX = 9
        const val TAIL_CRC_SIGNAL_INDEX = 2
        const val SOLE_DATA_SIGNAL_INDEX = 0
        const val MASK_ON_SIGNAL_INDEX = 1
        const val TEMP_SIGNAL_INDEX = 29
        const val MASK_PRESS_50_SIGNAL_INDEX = 46
        const val TGT_IPAP_50_SIGNAL_INDEX = 49
        const val TGT_IPAP_95_SIGNAL_INDEX = 50
        const val TGT_IPAP_MAX_SIGNAL_INDEX = 51
        const val AHI_SIGNAL_INDEX = 68
        const val HI_SIGNAL_INDEX = 69
        const val IDLE_RECORD_INDEX = 2
        const val LAST_USED_RECORD_INDEX = 1
        const val FIRST_USED_RECORD = 0L
        const val HEADER_OFFSET_SECONDS = 7
        const val HEADER_ONLY_FILE_BYTES = 2816L
        const val WITHIN = 1e-9

        val PLD_LABELS = arrayOf(
            "MaskPress.2s", "Press.2s", "EprPress.2s", "Leak.2s", "RespRate.2s",
            "TidVol.2s", "MinVent.2s", "Snore.2s", "FlowLim.2s", LABEL_CRC16,
        )
        val BRP_LABELS = arrayOf("Flow.40ms", "Press.40ms", LABEL_CRC16)
        val SAD_LABELS = arrayOf("Pulse.1s", "SpO2.1s", LABEL_CRC16)
        val DIR_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd")
        val STAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}
