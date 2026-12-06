package com.chuckiefan.somnipap.resmed.testing

import com.chuckiefan.somnipap.edf.testing.EdfFixtureWriter
import com.chuckiefan.somnipap.edf.testing.FixtureAnnotation
import com.chuckiefan.somnipap.edf.testing.FixtureRecord
import com.chuckiefan.somnipap.edf.testing.FixtureSignal
import com.chuckiefan.somnipap.edf.testing.FixtureSpec
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 按真实形态合成的 S10 SD 卡:目录布局、文件命名、EDF 头部与信号量程取自自有卡的头部实测,
 * 全部数值程序生成,不含任何真实卡数据;序列号固定 [SERIAL]。
 *
 * 读取层是项目自研的,不再受任何第三方 EDF 库的限制:头部文本按 UTF-8 解码,
 * 不要求 ASCII 标签,患者与录制字段也没有固定段数形态。
 *
 * 测试断言的数值一律经本对象的期望值函数导出,不直接写数字。
 */
object S10SyntheticCard {
    /** 夹具设备序列号(STR 录制字段内嵌 SRN=...) */
    const val SERIAL = "12345678"

    /** 合成卡的第一个治疗日 */
    val FIRST_NIGHT: LocalDate = LocalDate.of(2026, 11, 30)

    /** 合成卡选项 */
    data class Options(
        /** 治疗夜数量 */
        val nights: Int = 3,
        /** 接在有使用的治疗日之后、全为 -1 的 STR 记录条数 */
        val idleDays: Int = 1,
        /** 追加到每个 PLD 的未识别信号标签(插在 Crc16 之前) */
        val unknownSignalLabel: String? = null,
        /** 追加到每夜第一段 EVE 的未识别事件文本 */
        val unknownEventText: String? = null,
        val missingCrcOnFirstNight: Boolean = false,
        val withoutStr: Boolean = false,
        val strWithoutSerial: Boolean = false,
        /** 追加到 STR 的未识别信号标签 */
        val unknownStrSignalLabel: String? = null,
        /** 在第一夜的目录里再放一个次日早晨时间戳的 PLD */
        val morningPldAfterFirstNight: Boolean = false,
        /** 数据文件头起始时刻比文件名时间戳晚的秒数 */
        val headerOffsetSeconds: Int = 0,
    )

    /** 在 root 写出一张按真实形态的合成卡 */
    fun writeCard(root: Path, options: Options = Options()) {
        writeRootEntries(root)
        if (!options.withoutStr) {
            writeStr(root, options)
        }
        for (n in 0 until options.nights) {
            writeNight(root, n, options)
        }
        if (options.morningPldAfterFirstNight) {
            writeMorningPld(root, options)
        }
    }

    /* ---- 期望值函数:测试断言数值只经由这些函数 ---- */

    /** 夜序号 n 的治疗日 */
    fun sessionDateOf(n: Int): LocalDate = FIRST_NIGHT.plusDays(n.toLong())

    /** 夜序号 n 的使用时长期望值(分钟) */
    fun maskOnMinutes(n: Int): Double = MASK_ON_MINUTES_BASE.toDouble() + n

    /** 夜序号 n 的呼吸暂停低通气指数期望值(次/小时) */
    fun ahi(n: Int): Double = AHI_PHYSICAL_BASE + n

    /** 夜序号 n 的低通气指数期望值(次/小时) */
    fun hi(n: Int): Double = HI_PHYSICAL_BASE + n

    /** 夜序号 n 的呼吸暂停指数期望值(次/小时),恒等于 AHI 减 HI */
    fun ai(n: Int): Double = ahi(n) - hi(n)

    /** 夜序号 n 的漏气中位数期望值(升/分) */
    fun leakMedian(n: Int): Double = LEAK_MEDIAN_PHYSICAL_BASE + LEAK_PHYSICAL_STEP_PER_NIGHT * n

    /** 夜序号 n 的 95% 漏气期望值(升/分) */
    fun leak95p(n: Int): Double = LEAK_95P_PHYSICAL_BASE + LEAK_PHYSICAL_STEP_PER_NIGHT * n

    /** 漏气峰值期望值(升/分) */
    fun leakMax(): Double = LEAK_MAX_PHYSICAL

    /** 夜序号 n 的治疗压力中位数期望值(cmH2O) */
    fun pressureMedian(n: Int): Double = PRESSURE_PHYSICAL_BASE_MEDIAN + n

    /** 夜序号 n 的 95% 治疗压力期望值(cmH2O) */
    fun pressure95p(n: Int): Double = PRESSURE_PHYSICAL_BASE_95P + n

    /** 夜序号 n 的治疗压力峰值期望值(cmH2O) */
    fun pressureMax(n: Int): Double = PRESSURE_PHYSICAL_BASE_MAX + n

    /** 潮气量中位数期望值(毫升) */
    fun tidalVolumeMedian(): Double = TIDAL_VOLUME_MEDIAN_PHYSICAL

    /** 夜序号 n 的分钟通气量中位数期望值(升/分) */
    fun minuteVentilationMedian(n: Int): Double = MIN_VENT_PHYSICAL_BASE + n

    /** 夜序号 n 的压力下限设定期望值(cmH2O) */
    fun minPressure(n: Int): Double = MIN_PRESSURE_PHYSICAL_BASE + n

    /** 压力上限设定期望值(cmH2O) */
    fun maxPressure(): Double = MAX_PRESSURE_PHYSICAL

    /** 呼气压力释放档位期望值 */
    fun eprLevel(): Double = EPR_LEVEL_PHYSICAL

    /** PLD 面罩压力在记录 r 的期望物理值(cmH2O) */
    fun pldMaskPressure(r: Int): Double = PLD_MASK_PRESS_PHYSICAL_BASE + r

    /** PLD 治疗压力在记录 r 样本 k 的期望物理值(cmH2O) */
    fun pldPressure(r: Int, k: Int): Double = PLD_PRESS_PHYSICAL_BASE + PLD_PRESS_PHYSICAL_PER_STEP * (PLD_STEP_PER_RECORD * r + k)

    /** PLD 呼气末压力在记录 r 的期望物理值(cmH2O) */
    fun pldEpap(r: Int): Double = PLD_EPAP_PHYSICAL_BASE + r

    /** PLD 漏气在记录 r 的期望值(升/分) */
    fun pldLeak(r: Int): Double = PLD_LEAK_PHYSICAL_BASE + LEAK_PHYSICAL_STEP_PER_NIGHT * r

    /** PLD 呼吸率在记录 r 的期望值(次/分) */
    fun pldRespRate(r: Int): Double = PLD_RESP_RATE_PHYSICAL_BASE + r

    /** PLD 潮气量在记录 r 的期望值(毫升) */
    fun pldTidalVolume(r: Int): Double = PLD_TIDAL_PHYSICAL_BASE + PLD_TIDAL_PHYSICAL_STEP * r

    /** PLD 分钟通气量在记录 r 的期望值(升/分) */
    fun pldMinuteVentilation(r: Int): Double = PLD_MIN_VENT_PHYSICAL_BASE + r

    /** PLD 鼾声在记录 r 的期望值 */
    fun pldSnore(r: Int): Double = PLD_SNORE_PHYSICAL_BASE + PLD_SNORE_PHYSICAL_STEP * r

    /** PLD 气流受限程度在记录 r 的期望值(%) */
    fun pldFlowLimitation(r: Int): Double = PLD_FLOW_LIMIT_PHYSICAL_BASE + PLD_FLOW_LIMIT_PHYSICAL_STEP * r

    /** BRP 流量在全文件第 j 个样本处的期望值(L/s) */
    fun brpFlow(j: Int): Double = BRP_FLOW_PHYSICAL_BASE + BRP_FLOW_PHYSICAL_PER_SAMPLE * (j + BRP_FLOW_SAMPLE_OFFSET)

    /** BRP 压力在记录 r 的期望值(cmH2O) */
    fun brpPress(r: Int): Double = BRP_PRESS_PHYSICAL_BASE + r

    /** SAD 脉率在记录 r 的期望值(次/分) */
    fun sadPulse(r: Int): Double = (SAD_PULSE_BASE + r).toDouble()

    /** SAD 血氧在记录 r 的期望值(%) */
    fun sadSpo2(r: Int): Double = (SAD_SPO2_BASE + r).toDouble()

    /* ---- 私有常量:时刻、目录与文件命名 ---- */

    private val FIRST_SEGMENT_TIME = LocalTime.of(21, 30, 5)
    private val SECOND_SEGMENT_TIME = LocalTime.of(8, 15, 0)
    private val EMPTY_SEGMENT_TIME = LocalTime.of(9, 0, 0)
    private val MORNING_PLD_TIME = LocalTime.of(9, 15, 0)
    private val STR_START_TIME = LocalTime.of(12, 0, 0)
    private val DIR_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val STAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    private val DATE_TEXT_FORMAT = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH)

    private const val DATALOG_DIR = "DATALOG"
    private const val SETTINGS_DIR = "SETTINGS"
    private const val IDENTIFICATION_FILE = "Identification.tgt"
    private const val JOURNAL_FILE = "Journal.dat"
    private const val STR_FILE_NAME = "STR.edf"
    private const val FILE_SUFFIX_EDF = ".edf"
    private const val FILE_SUFFIX_CRC = ".crc"
    private const val TYPE_PLD = "PLD"
    private const val TYPE_BRP = "BRP"
    private const val TYPE_SAD = "SAD"
    private const val TYPE_EVE = "EVE"
    private const val TYPE_CSL = "CSL"

    /* ---- 私有常量:头部字段与设备标识 ---- */

    private const val PATIENT_FIELD = "X X X X AB31 3DB1"
    private const val RESERVED_PLAIN_EDF = "EDF"
    private const val RESERVED_EDF_PLUS_D = "EDF+D"
    private const val RECORDING_WITH_SERIAL = "Startdate %s X X X SRN=%s  MID=%d  VID=%d"
    private const val RECORDING_WITHOUT_SERIAL = "Startdate %s X X X X X X"
    private const val DEVICE_MID = 36
    private const val DEVICE_VID = 26

    /* ---- 私有常量:每段记录数与记录时长 ---- */

    private const val STR_RECORD_DURATION_SECONDS = 86400L
    private const val DATA_RECORD_DURATION_SECONDS = 60L
    private const val ANNOTATION_RECORD_DURATION_SECONDS = 0L
    private const val PLD_RECORDS_FIRST = 3
    private const val BRP_RECORDS_FIRST = 2
    private const val SAD_RECORDS_FIRST = 3
    private const val RECORDS_PER_SECOND_SEGMENT = 1
    private const val MORNING_PLD_RECORDS = 1

    /* ---- 私有常量:STR 数字值(基值 + 每夜步进) ---- */

    private const val MASK_ON_MINUTES_BASE = 420
    private const val PRESSURE_DIGITAL_BASE_MEDIAN = 400
    private const val PRESSURE_DIGITAL_BASE_95P = 450
    private const val PRESSURE_DIGITAL_BASE_MAX = 500
    private const val PRESSURE_DIGITAL_STEP_PER_NIGHT = 50
    private const val MIN_VENT_DIGITAL_BASE = 48
    private const val MIN_VENT_DIGITAL_STEP = 8
    private const val TIDAL_DIGITAL_MEDIAN = 25
    private const val LEAK_MEDIAN_DIGITAL_BASE = 10
    private const val LEAK_95P_DIGITAL_BASE = 15
    private const val LEAK_MAX_DIGITAL = 25
    private const val AHI_DIGITAL_BASE = 45
    private const val HI_DIGITAL_BASE = 35
    private const val AI_DIGITAL = 10
    private const val EVENT_DIGITAL_STEP_PER_NIGHT = 10
    private const val MIN_PRESSURE_DIGITAL_BASE = 300
    private const val MAX_PRESSURE_DIGITAL = 700
    private const val RAMP_TIME_DIGITAL = 10
    private const val HUM_LEVEL_DIGITAL = 3
    private const val TEMP_DIGITAL = 270
    private const val EPR_LEVEL_DIGITAL = 100

    /* ---- 私有常量:期望值函数的物理基值与步进 ---- */

    private const val AHI_PHYSICAL_BASE = 4.5
    private const val HI_PHYSICAL_BASE = 3.5
    private const val LEAK_PHYSICAL_STEP_PER_NIGHT = 1.2
    private const val LEAK_MEDIAN_PHYSICAL_BASE = 12.0
    private const val LEAK_95P_PHYSICAL_BASE = 18.0
    private const val LEAK_MAX_PHYSICAL = 30.0
    private const val PRESSURE_PHYSICAL_BASE_MEDIAN = 8.0
    private const val PRESSURE_PHYSICAL_BASE_95P = 9.0
    private const val PRESSURE_PHYSICAL_BASE_MAX = 10.0
    private const val TIDAL_VOLUME_MEDIAN_PHYSICAL = 500.0
    private const val MIN_VENT_PHYSICAL_BASE = 6.0
    private const val MIN_PRESSURE_PHYSICAL_BASE = 6.0
    private const val MAX_PRESSURE_PHYSICAL = 14.0
    private const val EPR_LEVEL_PHYSICAL = 2.0
    private const val PLD_MASK_PRESS_PHYSICAL_BASE = 16.0
    private const val PLD_PRESS_PHYSICAL_BASE = 10.0
    private const val PLD_PRESS_PHYSICAL_PER_STEP = 0.02
    private const val PLD_STEP_PER_RECORD = 50
    private const val PLD_EPAP_PHYSICAL_BASE = 8.0
    private const val PLD_LEAK_PHYSICAL_BASE = 18.0
    private const val PLD_RESP_RATE_PHYSICAL_BASE = 14.0
    private const val PLD_TIDAL_PHYSICAL_BASE = 600.0
    private const val PLD_TIDAL_PHYSICAL_STEP = 100.0
    private const val PLD_MIN_VENT_PHYSICAL_BASE = 6.0
    private const val PLD_SNORE_PHYSICAL_BASE = 0.5
    private const val PLD_SNORE_PHYSICAL_STEP = 0.5
    private const val PLD_FLOW_LIMIT_PHYSICAL_BASE = 10.0
    private const val PLD_FLOW_LIMIT_PHYSICAL_STEP = 10.0
    private const val BRP_FLOW_PHYSICAL_BASE = -2.0
    private const val BRP_FLOW_PHYSICAL_PER_SAMPLE = 0.002
    private const val BRP_FLOW_SAMPLE_OFFSET = 1000
    private const val BRP_PRESS_PHYSICAL_BASE = 10.0
    private const val SAD_PULSE_BASE = 60
    private const val SAD_SPO2_BASE = 95

    /* ---- 根目录与 STR ---- */

    private val CRC_CONTENT = ByteArray(0)

    /* 根目录:空的 SETTINGS 目录、Identification.tgt 与 Journal.dat;不写 STR.crc */
    private fun writeRootEntries(root: Path) {
        Files.createDirectories(root.resolve(SETTINGS_DIR))
        Files.write(root.resolve(IDENTIFICATION_FILE), CRC_CONTENT)
        Files.write(root.resolve(JOURNAL_FILE), CRC_CONTENT)
    }

    /* STR.edf:普通 EDF,记录时长一天,前 nights 条为有使用的治疗日,其后全为 -1 */
    private fun writeStr(root: Path, options: Options) {
        val start = LocalDateTime.of(FIRST_NIGHT, STR_START_TIME)
        val signals = S10SyntheticCardSignals.strSignalsOf(options.unknownStrSignalLabel)
        val records = (0 until options.nights + options.idleDays).map { n -> strRecord(n, signals, options.nights) }
        EdfFixtureWriter.write(
            FixtureSpec(
                path = root.resolve(STR_FILE_NAME),
                patient = PATIENT_FIELD,
                recording = recordingOf(start, withSerial = !options.strWithoutSerial),
                reserved = RESERVED_PLAIN_EDF,
                start = start,
                recordDurationSeconds = STR_RECORD_DURATION_SECONDS,
                signals = signals,
                records = records,
            ),
        )
    }

    /* STR 单条记录:治疗日之内取公式值,未使用日全信号 -1 */
    private fun strRecord(n: Int, signals: List<FixtureSignal>, nights: Int): FixtureRecord {
        if (n >= nights) {
            return FixtureRecord(signals.map { ShortArray(it.samplesPerRecord) { -1 } })
        }
        val overrides = strOverrideValues(n)
        return FixtureRecord(signals.map { strSamples(it, overrides) })
    }

    /* 有使用的治疗日 n 的信号数字值:未列出的信号取量程下限 */
    private fun strOverrideValues(n: Int): Map<String, Int> = mapOf(
        "Date" to sessionDateOf(n).toEpochDay().toInt(),
        "Duration" to MASK_ON_MINUTES_BASE + n,
        "Mode" to 1,
        "S.RampTime" to RAMP_TIME_DIGITAL,
        "S.EPR.EPREnable" to 1,
        "S.EPR.Level" to EPR_LEVEL_DIGITAL,
        "S.EPR.EPRType" to 1,
        "S.AS.MaxPress" to MAX_PRESSURE_DIGITAL,
        "S.AS.MinPress" to MIN_PRESSURE_DIGITAL_BASE + PRESSURE_DIGITAL_STEP_PER_NIGHT * n,
        "S.HumLevel" to HUM_LEVEL_DIGITAL,
        "S.Temp" to TEMP_DIGITAL,
        /* 治疗压力三元组落在 TgtIPAP.*(标签目录的 PRESSURE 汇总信号),MaskPress.* 落回量程下限 */
        "TgtIPAP.50" to PRESSURE_DIGITAL_BASE_MEDIAN + PRESSURE_DIGITAL_STEP_PER_NIGHT * n,
        "TgtIPAP.95" to PRESSURE_DIGITAL_BASE_95P + PRESSURE_DIGITAL_STEP_PER_NIGHT * n,
        "TgtIPAP.Max" to PRESSURE_DIGITAL_BASE_MAX + PRESSURE_DIGITAL_STEP_PER_NIGHT * n,
        "Leak.50" to LEAK_MEDIAN_DIGITAL_BASE + n,
        "Leak.95" to LEAK_95P_DIGITAL_BASE + n,
        "Leak.Max" to LEAK_MAX_DIGITAL,
        "MinVent.50" to MIN_VENT_DIGITAL_BASE + MIN_VENT_DIGITAL_STEP * n,
        "TidVol.50" to TIDAL_DIGITAL_MEDIAN,
        "AHI" to AHI_DIGITAL_BASE + EVENT_DIGITAL_STEP_PER_NIGHT * n,
        "HI" to HI_DIGITAL_BASE + EVENT_DIGITAL_STEP_PER_NIGHT * n,
        "AI" to AI_DIGITAL,
    )

    /* 单个信号的样本:MaskOn/MaskOff 首样本为特征值其余 -1,其余信号整条记录同值 */
    private fun strSamples(signal: FixtureSignal, overrides: Map<String, Int>): ShortArray {
        if (signal.label == S10SyntheticCardSignals.LABEL_MASK_ON || signal.label == S10SyntheticCardSignals.LABEL_MASK_OFF) {
            return S10SyntheticCardRecords.maskSamples(signal.label == S10SyntheticCardSignals.LABEL_MASK_ON)
        }
        val digital = overrides[signal.label] ?: signal.digitalMinimum
        return ShortArray(signal.samplesPerRecord) { digital.toShort() }
    }

    /* ---- 每夜目录与三个分段 ---- */

    /* 单个治疗夜:DATALOG/治疗日 目录下三个分段,目录名用治疗日 */
    private fun writeNight(root: Path, n: Int, options: Options) {
        val day = sessionDateOf(n)
        val dir = Files.createDirectories(root.resolve(DATALOG_DIR).resolve(DIR_FORMAT.format(day)))
        writeFirstSegment(Segment(dir, day.atTime(FIRST_SEGMENT_TIME), options.headerOffsetSeconds), n, options)
        writeSecondSegment(Segment(dir, day.plusDays(1).atTime(SECOND_SEGMENT_TIME), options.headerOffsetSeconds), options)
        writeEmptyPld(Segment(dir, day.plusDays(1).atTime(EMPTY_SEGMENT_TIME), options.headerOffsetSeconds), options)
    }

    /* 第一段:五类文件各带固定记录数;第一夜可按选项缺 PLD 的 .crc */
    private fun writeFirstSegment(segment: Segment, n: Int, options: Options) {
        val pld = segment.file(TYPE_PLD)
        writePld(pld, options, PLD_RECORDS_FIRST)
        if (!(options.missingCrcOnFirstNight && n == 0)) {
            writeCrc(pld)
        }
        writeBrp(segment.file(TYPE_BRP), BRP_RECORDS_FIRST)
        writeSad(segment.file(TYPE_SAD), SAD_RECORDS_FIRST, missing = false)
        writeAnnotations(segment.file(TYPE_EVE), S10SyntheticCardRecords.eveAnnotationLists(options.unknownEventText))
        writeAnnotations(segment.file(TYPE_CSL), S10SyntheticCardRecords.cslAnnotationLists())
    }

    /* 第二段:同五类文件各 1 条记录,第二段的 SAD 两个信号全为 -1 */
    private fun writeSecondSegment(segment: Segment, options: Options) {
        val pld = segment.file(TYPE_PLD)
        writePld(pld, options, RECORDS_PER_SECOND_SEGMENT)
        writeCrc(pld)
        writeBrp(segment.file(TYPE_BRP), RECORDS_PER_SECOND_SEGMENT)
        writeSad(segment.file(TYPE_SAD), RECORDS_PER_SECOND_SEGMENT, missing = true)
        writeAnnotations(segment.file(TYPE_EVE), S10SyntheticCardRecords.secondSegmentAnnotationLists())
        writeAnnotations(segment.file(TYPE_CSL), S10SyntheticCardRecords.secondSegmentAnnotationLists())
    }

    /* 空段:只有文件头的 PLD(零记录文件)与同名 .crc */
    private fun writeEmptyPld(segment: Segment, options: Options) {
        val pld = segment.file(TYPE_PLD)
        writePld(pld, options, 0)
        writeCrc(pld)
    }

    /* 第一夜目录里的次日早晨 PLD:1 条记录,取值公式与普通 PLD 相同 */
    private fun writeMorningPld(root: Path, options: Options) {
        val dir = Files.createDirectories(root.resolve(DATALOG_DIR).resolve(DIR_FORMAT.format(sessionDateOf(0))))
        val timestamp = sessionDateOf(0).plusDays(1).atTime(MORNING_PLD_TIME)
        val pld = DataFile(dir, timestamp, TYPE_PLD, options.headerOffsetSeconds)
        writePld(pld, options, MORNING_PLD_RECORDS)
        writeCrc(pld)
    }

    /* 同名 .crc 占位文件(空文件) */
    private fun writeCrc(file: DataFile) {
        Files.write(file.crcPath, CRC_CONTENT)
    }

    /* ---- 数据文件写出 ---- */

    /* PLD:9 个治疗信号加 Crc16,按选项在 Crc16 之前插入未识别信号 */
    private fun writePld(file: DataFile, options: Options, records: Int) {
        val signals = S10SyntheticCardSignals.pldSignals(options.unknownSignalLabel)
        EdfFixtureWriter.write(
            FixtureSpec(
                path = file.edfPath,
                patient = PATIENT_FIELD,
                recording = recordingOf(file.start),
                reserved = RESERVED_PLAIN_EDF,
                start = file.start,
                recordDurationSeconds = DATA_RECORD_DURATION_SECONDS,
                signals = signals,
                records = (0 until records).map { r -> S10SyntheticCardRecords.pldRecord(r, signals) },
                headerOnly = records == 0,
            ),
        )
    }

    /* BRP:流量与压力各 1500 样本加 Crc16 */
    private fun writeBrp(file: DataFile, records: Int) {
        val signals = S10SyntheticCardSignals.brpSignals
        EdfFixtureWriter.write(
            FixtureSpec(
                path = file.edfPath,
                patient = PATIENT_FIELD,
                recording = recordingOf(file.start),
                reserved = RESERVED_PLAIN_EDF,
                start = file.start,
                recordDurationSeconds = DATA_RECORD_DURATION_SECONDS,
                signals = signals,
                records = (0 until records).map { r -> S10SyntheticCardRecords.brpRecord(r, signals) },
            ),
        )
        writeCrc(file)
    }

    /* SAD:脉率与血氧各 60 样本加 Crc16;第二段的两个信号全为 -1 */
    private fun writeSad(file: DataFile, records: Int, missing: Boolean) {
        val signals = S10SyntheticCardSignals.sadSignals
        EdfFixtureWriter.write(
            FixtureSpec(
                path = file.edfPath,
                patient = PATIENT_FIELD,
                recording = recordingOf(file.start),
                reserved = RESERVED_PLAIN_EDF,
                start = file.start,
                recordDurationSeconds = DATA_RECORD_DURATION_SECONDS,
                signals = signals,
                records = (0 until records).map { r -> S10SyntheticCardRecords.sadRecord(r, signals, missing) },
            ),
        )
        writeCrc(file)
    }

    /* EVE/CSL:EDF+D 形态,标注通道在首位,数据信号只有 Crc16(样本值为记录序号) */
    private fun writeAnnotations(file: DataFile, annotations: List<List<FixtureAnnotation>>) {
        val signals = listOf(S10SyntheticCardSignals.crc16Signal())
        val records =
            annotations.mapIndexed { r, list -> FixtureRecord(samples = listOf(shortArrayOf(r.toShort())), annotations = list) }
        EdfFixtureWriter.write(
            FixtureSpec(
                path = file.edfPath,
                patient = PATIENT_FIELD,
                recording = recordingOf(file.start),
                reserved = RESERVED_EDF_PLUS_D,
                start = file.start,
                recordDurationSeconds = ANNOTATION_RECORD_DURATION_SECONDS,
                signals = signals,
                records = records,
                annotationFirst = true,
            ),
        )
        writeCrc(file)
    }

    /* ---- 录制字段与落点 ---- */

    /* 录制字段:Startdate 与头部起始日期一致,其后为占位与设备标识段;省略序列号时全用占位段 */
    private fun recordingOf(start: LocalDateTime, withSerial: Boolean = true): String {
        if (!withSerial) {
            return RECORDING_WITHOUT_SERIAL.format(dateText(start))
        }
        return RECORDING_WITH_SERIAL.format(dateText(start), SERIAL, DEVICE_MID, DEVICE_VID)
    }

    /* Startdate 的日期文本:dd-MMM-yyyy 大写月份 */
    private fun dateText(start: LocalDateTime): String = DATE_TEXT_FORMAT.format(start).uppercase(Locale.ENGLISH)

    /* 单个分段:目录与文件名时间戳、头部起始偏移秒 */
    private data class Segment(val dir: Path, val timestamp: LocalDateTime, val headerOffsetSeconds: Int) {
        fun file(type: String): DataFile = DataFile(dir, timestamp, type, headerOffsetSeconds)
    }

    /* 单个数据文件的落点:目录、文件名时间戳、类型与头部偏移秒 */
    private data class DataFile(val dir: Path, val timestamp: LocalDateTime, val type: String, val headerOffsetSeconds: Int) {
        /** 头部起始时刻:文件名时间戳加偏移秒 */
        val start: LocalDateTime
            get() = timestamp.plusSeconds(headerOffsetSeconds.toLong())

        /** EDF 文件路径 */
        val edfPath: Path
            get() = dir.resolve("${STAMP_FORMAT.format(timestamp)}_$type$FILE_SUFFIX_EDF")

        /** 同名 .crc 占位文件路径 */
        val crcPath: Path
            get() = dir.resolve("${STAMP_FORMAT.format(timestamp)}_$type$FILE_SUFFIX_CRC")
    }
}

/**
 * 按真实形态合成卡的信号清单与量程:STR/PLD/BRP/SAD 各文件的信号顺序、单位与
 * 物理量程取自自有卡头部实测;本对象只管信号定义,不含任何样本数值。
 */
private object S10SyntheticCardSignals {
    /* 数据信号里被记录构建与选项定位引用的标签 */
    const val LABEL_MASK_ON = "MaskOn"
    const val LABEL_MASK_OFF = "MaskOff"
    const val LABEL_CRC16 = "Crc16"
    const val LABEL_FLOW_40MS = "Flow.40ms"
    const val LABEL_PRESS_40MS = "Press.40ms"
    const val LABEL_PULSE_1S = "Pulse.1s"
    const val LABEL_SPO2_1S = "SpO2.1s"

    /* 单位 */
    private const val UNIT_MIN = "min."
    private const val UNIT_HRS = "hrs"
    private const val UNIT_CMH2O = "cmH2O"
    private const val UNIT_LS = "L/s"
    private const val UNIT_LMIN = "L/min"
    private const val UNIT_MGL = "mg/L"
    private const val UNIT_PERCENT = "%"
    private const val UNIT_BPM = "bpm"
    private const val UNIT_LITRE = "L"
    private const val UNIT_CELSIUS = "°C"
    private const val UNIT_X = "x"

    private const val MASK_SUMMARY_SAMPLES = 10
    private const val PLD_SAMPLES_PER_RECORD = 30
    private const val BRP_SAMPLES_PER_RECORD = 1500
    private const val SAD_SAMPLES_PER_RECORD = 60
    private const val DIGITAL_FLOOR = -32768
    private const val DIGITAL_CEILING = 32767

    /* ---- STR 的 80 个信号按实测顺序,分六段定义 ---- */

    private val strIdentitySignals: List<FixtureSignal> =
        listOf(
            sameRange("Date", high = 24836.0),
            tenSamples(LABEL_MASK_ON),
            tenSamples(LABEL_MASK_OFF),
            sameRange("MaskEvents", high = 255.0),
            sameRange("Duration", UNIT_MIN, 1440.0),
            sameRange("OnDuration", UNIT_MIN, 1440.0),
            sameRange("PatientHours", UNIT_HRS, 65534.0),
        )

    private val strSetupSignals: List<FixtureSignal> =
        listOf(
            flag("Mode"),
            flag("S.RampEnable"),
            FixtureSignal(
                "S.RampTime",
                unit = UNIT_MIN,
                samplesPerRecord = 1,
                physicalMinimum = 5.0,
                physicalMaximum = 45.0,
                digitalMinimum = 5,
                digitalMaximum = 45,
            ),
            rangedPress("S.C.StartPress"),
            rangedPress("S.C.Press"),
            flag("S.EPR.ClinEnable"),
            flag("S.EPR.EPREnable"),
            FixtureSignal(
                "S.EPR.Level",
                unit = UNIT_CMH2O,
                samplesPerRecord = 1,
                physicalMinimum = 1.0,
                physicalMaximum = 3.0,
                digitalMinimum = 50,
                digitalMaximum = 150,
            ),
            flag("S.EPR.EPRType"),
            flag("S.AS.Comfort"),
            rangedPress("S.AS.StartPress"),
            rangedPress("S.AS.MaxPress"),
            rangedPress("S.AS.MinPress"),
        )

    private val strComfortSignals: List<FixtureSignal> =
        listOf(
            flag("S.SmartStart"),
            flag("S.PtAccess"),
            flag("S.ABFilter"),
            flag("S.Mask"),
            flag("S.Tube"),
            flag("S.ClimateControl"),
            flag("S.HumEnable"),
            FixtureSignal(
                "S.HumLevel",
                unit = "",
                samplesPerRecord = 1,
                physicalMinimum = 1.0,
                physicalMaximum = 8.0,
                digitalMinimum = 1,
                digitalMaximum = 8,
            ),
            flag("S.TempEnable"),
            FixtureSignal(
                "S.Temp",
                unit = UNIT_CELSIUS,
                unitCharset = Charsets.UTF_8,
                samplesPerRecord = 1,
                physicalMinimum = 16.0,
                physicalMaximum = 30.0,
                digitalMinimum = 160,
                digitalMaximum = 300,
            ),
        )

    private val strClimateSignals: List<FixtureSignal> =
        listOf(
            flag("HeatedTube"),
            flag("Humidifier"),
            blowPress("BlowPress.95"),
            blowPress("BlowPress.5"),
            flowRate("Flow.95"),
            flowRate("Flow.5"),
            FixtureSignal(
                "BlowFlow.50",
                unit = UNIT_LMIN,
                samplesPerRecord = 1,
                physicalMinimum = 0.0,
                physicalMaximum = 250.0,
                digitalMinimum = 0,
                digitalMaximum = 25000,
            ),
            sameRange("AmbHumidity.50", UNIT_MGL, 100.0),
            FixtureSignal(
                "HumTemp.50",
                unit = UNIT_CELSIUS,
                unitCharset = Charsets.UTF_8,
                samplesPerRecord = 1,
                physicalMinimum = 0.0,
                physicalMaximum = 95.0,
                digitalMinimum = 0,
                digitalMaximum = 950,
            ),
            FixtureSignal(
                "HTubeTemp.50",
                unit = UNIT_CELSIUS,
                unitCharset = Charsets.UTF_8,
                samplesPerRecord = 1,
                physicalMinimum = 0.0,
                physicalMaximum = 40.0,
                digitalMinimum = 0,
                digitalMaximum = 400,
            ),
            sameRange("HTubePow.50", high = 100.0),
            sameRange("HumPow.50", high = 100.0),
            sameRange("SpO2.50", UNIT_PERCENT, 100.0),
            sameRange("SpO2.95", UNIT_PERCENT, 100.0),
            sameRange("SpO2.Max", UNIT_PERCENT, 100.0),
            sameRange("SpO2Thresh", UNIT_MIN, 1440.0),
        )

    private val strSummarySignals: List<FixtureSignal> =
        listOf(
            pressSummary("MaskPress.50"),
            pressSummary("MaskPress.95"),
            pressSummary("MaskPress.Max"),
            pressSummary("TgtIPAP.50"),
            pressSummary("TgtIPAP.95"),
            pressSummary("TgtIPAP.Max"),
            pressSummary("TgtEPAP.50"),
            pressSummary("TgtEPAP.95"),
            pressSummary("TgtEPAP.Max"),
            leakSummary("Leak.50"),
            leakSummary("Leak.95"),
            leakSummary("Leak.70"),
            leakSummary("Leak.Max"),
            ventSummary("MinVent.50"),
            ventSummary("MinVent.95"),
            ventSummary("MinVent.Max"),
            rateSummary("RespRate.50"),
            rateSummary("RespRate.95"),
            rateSummary("RespRate.Max"),
            volumeSummary("TidVol.50"),
            volumeSummary("TidVol.95"),
            volumeSummary("TidVol.Max"),
        )

    private val strEventSignals: List<FixtureSignal> =
        listOf(
            eventSummary("AHI"),
            eventSummary("HI"),
            eventSummary("AI"),
            eventSummary("OAI"),
            eventSummary("CAI"),
            eventSummary("UAI"),
            sameRange("CSR", high = 1440.0),
            flag("Fault.Device"),
            flag("Fault.Alarm"),
            flag("Fault.Humidifier"),
            flag("Fault.HeatedTube"),
            crc16Signal(),
        )

    /* STR 的 80 个信号按实测顺序拼成整表 */
    val strTable: List<FixtureSignal> =
        strIdentitySignals + strSetupSignals + strComfortSignals + strClimateSignals + strSummarySignals + strEventSignals

    /* STR 信号清单:80 个实测信号,按选项追加第 81 个未识别信号 */
    fun strSignalsOf(unknownLabel: String?): List<FixtureSignal> {
        if (unknownLabel == null) {
            return strTable
        }
        val unknown = FixtureSignal(
            unknownLabel,
            unit = UNIT_X,
            samplesPerRecord = 1,
            physicalMinimum = 0.0,
            physicalMaximum = 1.0,
            digitalMinimum = 0,
            digitalMaximum = 1,
        )
        return strTable + unknown
    }

    /* ---- PLD / BRP / SAD 的信号清单 ---- */

    /* PLD 的 9 个治疗信号按实测顺序与量程,每记录 30 个样本 */
    private val pldTherapySignals: List<FixtureSignal> =
        listOf(
            FixtureSignal(
                "MaskPress.2s",
                unit = UNIT_CMH2O,
                samplesPerRecord = PLD_SAMPLES_PER_RECORD,
                physicalMinimum = 0.0,
                physicalMaximum = 40.0,
                digitalMinimum = 0,
                digitalMaximum = 2000,
            ),
            FixtureSignal(
                "Press.2s",
                unit = UNIT_CMH2O,
                samplesPerRecord = PLD_SAMPLES_PER_RECORD,
                physicalMinimum = 0.0,
                physicalMaximum = 30.0,
                digitalMinimum = 0,
                digitalMaximum = 1500,
            ),
            FixtureSignal(
                "EprPress.2s",
                unit = UNIT_CMH2O,
                samplesPerRecord = PLD_SAMPLES_PER_RECORD,
                physicalMinimum = 0.0,
                physicalMaximum = 30.0,
                digitalMinimum = 0,
                digitalMaximum = 1500,
            ),
            FixtureSignal(
                "Leak.2s",
                unit = UNIT_LS,
                samplesPerRecord = PLD_SAMPLES_PER_RECORD,
                physicalMinimum = 0.0,
                physicalMaximum = 2.0,
                digitalMinimum = 0,
                digitalMaximum = 100,
            ),
            FixtureSignal(
                "RespRate.2s",
                unit = UNIT_BPM,
                samplesPerRecord = PLD_SAMPLES_PER_RECORD,
                physicalMinimum = 0.0,
                physicalMaximum = 50.0,
                digitalMinimum = 0,
                digitalMaximum = 250,
            ),
            FixtureSignal(
                "TidVol.2s",
                unit = UNIT_LITRE,
                samplesPerRecord = PLD_SAMPLES_PER_RECORD,
                physicalMinimum = 0.0,
                physicalMaximum = 4.0,
                digitalMinimum = 0,
                digitalMaximum = 200,
            ),
            FixtureSignal(
                "MinVent.2s",
                unit = UNIT_LMIN,
                samplesPerRecord = PLD_SAMPLES_PER_RECORD,
                physicalMinimum = 0.0,
                physicalMaximum = 30.0,
                digitalMinimum = 0,
                digitalMaximum = 240,
            ),
            FixtureSignal(
                "Snore.2s",
                unit = "",
                samplesPerRecord = PLD_SAMPLES_PER_RECORD,
                physicalMinimum = 0.0,
                physicalMaximum = 5.0,
                digitalMinimum = 0,
                digitalMaximum = 250,
            ),
            FixtureSignal(
                "FlowLim.2s",
                unit = "",
                samplesPerRecord = PLD_SAMPLES_PER_RECORD,
                physicalMinimum = 0.0,
                physicalMaximum = 1.0,
                digitalMinimum = 0,
                digitalMaximum = 100,
            ),
        )

    /* PLD 信号清单:治疗信号加 Crc16,未识别信号插在 Crc16 之前 */
    fun pldSignals(unknownLabel: String?): List<FixtureSignal> {
        val therapy = pldTherapySignals + crc16Signal()
        if (unknownLabel == null) {
            return therapy
        }
        val unknown = FixtureSignal(
            unknownLabel,
            unit = UNIT_X,
            samplesPerRecord = PLD_SAMPLES_PER_RECORD,
            physicalMinimum = 0.0,
            physicalMaximum = 1.0,
            digitalMinimum = 0,
            digitalMaximum = 1,
        )
        return pldTherapySignals + unknown + crc16Signal()
    }

    /* BRP:流量与压力各 1500 样本加 Crc16 */
    val brpSignals: List<FixtureSignal> =
        listOf(
            FixtureSignal(
                LABEL_FLOW_40MS,
                unit = UNIT_LS,
                samplesPerRecord = BRP_SAMPLES_PER_RECORD,
                physicalMinimum = -2.0,
                physicalMaximum = 3.0,
                digitalMinimum = -1000,
                digitalMaximum = 1500,
            ),
            FixtureSignal(
                LABEL_PRESS_40MS,
                unit = UNIT_CMH2O,
                samplesPerRecord = BRP_SAMPLES_PER_RECORD,
                physicalMinimum = 0.0,
                physicalMaximum = 40.0,
                digitalMinimum = 0,
                digitalMaximum = 2000,
            ),
            crc16Signal(),
        )

    /* SAD:脉率与血氧各 60 样本加 Crc16 */
    val sadSignals: List<FixtureSignal> =
        listOf(
            FixtureSignal(
                LABEL_PULSE_1S,
                unit = UNIT_BPM,
                samplesPerRecord = SAD_SAMPLES_PER_RECORD,
                physicalMinimum = 18.0,
                physicalMaximum = 300.0,
                digitalMinimum = 18,
                digitalMaximum = 300,
            ),
            FixtureSignal(
                LABEL_SPO2_1S,
                unit = UNIT_PERCENT,
                samplesPerRecord = SAD_SAMPLES_PER_RECORD,
                physicalMinimum = 0.0,
                physicalMaximum = 100.0,
                digitalMinimum = 0,
                digitalMaximum = 100,
            ),
            crc16Signal(),
        )

    /* Crc16 信号:量程为 16 位数字全幅,每记录 1 个样本 */
    fun crc16Signal(): FixtureSignal = FixtureSignal(
        LABEL_CRC16,
        unit = "",
        samplesPerRecord = 1,
        physicalMinimum = DIGITAL_FLOOR.toDouble(),
        physicalMaximum = DIGITAL_CEILING.toDouble(),
        digitalMinimum = DIGITAL_FLOOR,
        digitalMaximum = DIGITAL_CEILING,
    )

    /* ---- 量程构建辅助 ---- */

    /* 物理量程与数字量程同宽的信号(下限 0,每记录 1 个样本) */
    private fun sameRange(label: String, unit: String = "", high: Double): FixtureSignal = FixtureSignal(
        label,
        unit = unit,
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = high,
        digitalMinimum = 0,
        digitalMaximum = high.toInt(),
    )

    /* 每记录 10 个样本的使用时段汇总 0..1440 ↔ 0..1440 */
    private fun tenSamples(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = UNIT_MIN,
        samplesPerRecord = MASK_SUMMARY_SAMPLES,
        physicalMinimum = 0.0,
        physicalMaximum = 1440.0,
        digitalMinimum = 0,
        digitalMaximum = 1440,
    )

    /* 开关型设定信号 0..16 ↔ 0..16 */
    private fun flag(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = "",
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 16.0,
        digitalMinimum = 0,
        digitalMaximum = 16,
    )

    /* 压力设定信号 4..20 ↔ 200..1000 */
    private fun rangedPress(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = UNIT_CMH2O,
        samplesPerRecord = 1,
        physicalMinimum = 4.0,
        physicalMaximum = 20.0,
        digitalMinimum = 200,
        digitalMaximum = 1000,
    )

    /* 面罩与目标压力汇总 0..30 ↔ 0..1500 */
    private fun pressSummary(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = UNIT_CMH2O,
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 30.0,
        digitalMinimum = 0,
        digitalMaximum = 1500,
    )

    /* 漏气汇总 0..2 ↔ 0..100 */
    private fun leakSummary(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = UNIT_LS,
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 2.0,
        digitalMinimum = 0,
        digitalMaximum = 100,
    )

    /* 分钟通气量汇总 0..30 ↔ 0..240 */
    private fun ventSummary(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = UNIT_LMIN,
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 30.0,
        digitalMinimum = 0,
        digitalMaximum = 240,
    )

    /* 呼吸率汇总 0..50 ↔ 0..250 */
    private fun rateSummary(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = UNIT_BPM,
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 50.0,
        digitalMinimum = 0,
        digitalMaximum = 250,
    )

    /* 潮气量汇总 0..4 ↔ 0..200 */
    private fun volumeSummary(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = UNIT_LITRE,
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 4.0,
        digitalMinimum = 0,
        digitalMaximum = 200,
    )

    /* 呼吸事件指数汇总 0..240 ↔ 0..2400 */
    private fun eventSummary(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = "",
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 240.0,
        digitalMinimum = 0,
        digitalMaximum = 2400,
    )

    /* 鼓风压力 0..45 ↔ 0..2250 */
    private fun blowPress(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = UNIT_CMH2O,
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 45.0,
        digitalMinimum = 0,
        digitalMaximum = 2250,
    )

    /* 吸气流速 0..3 ↔ 0..1500 */
    private fun flowRate(label: String): FixtureSignal = FixtureSignal(
        label,
        unit = UNIT_LS,
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 3.0,
        digitalMinimum = 0,
        digitalMaximum = 1500,
    )
}

/**
 * 按真实形态合成卡的记录内容:各数据文件每条记录的样本数字值公式与
 * EVE/CSL 每条记录的标注;数值全部程序生成,物理期望值经 [S10SyntheticCard] 的期望值函数导出。
 */
private object S10SyntheticCardRecords {
    /* ---- PLD 数字值 ---- */

    private const val PLD_STEP_PER_RECORD = 50
    private const val PLD_MASK_PRESS_BASE = 800
    private const val PLD_PRESS_BASE = 500
    private const val PLD_EPAP_BASE = 400
    private const val PLD_LEAK_BASE = 15
    private const val PLD_RESP_RATE_BASE = 70
    private const val PLD_RESP_RATE_STEP = 5
    private const val PLD_TIDAL_BASE = 30
    private const val PLD_TIDAL_STEP = 5
    private const val PLD_MIN_VENT_BASE = 48
    private const val PLD_MIN_VENT_STEP = 8
    private const val PLD_SNORE_BASE = 25
    private const val PLD_SNORE_STEP = 25
    private const val PLD_FLOW_LIMIT_BASE = 10
    private const val PLD_FLOW_LIMIT_STEP = 10

    /* ---- BRP 与 SAD 数字值 ---- */

    private const val BRP_SAMPLES_PER_RECORD = 1500
    private const val BRP_PRESS_BASE = 500
    private const val BRP_PRESS_STEP_PER_RECORD = 50
    private const val SAD_PULSE_BASE = 60
    private const val SAD_SPO2_BASE = 95

    /* ---- STR 的 MaskOn/MaskOff ---- */

    private const val MASK_SUMMARY_SAMPLES = 10
    private const val MASK_ON_DIGITAL = 1200
    private const val MASK_OFF_DIGITAL = 1300

    /* ---- EVE/CSL 的事件文本与标注时刻 ---- */

    private const val EVENT_RECORDING_STARTS = "Recording starts"
    private const val EVENT_OBSTRUCTIVE_APNEA = "Obstructive Apnea"
    private const val EVENT_HYPOPNEA = "Hypopnea"
    private const val EVENT_APNEA = "Apnea"
    private const val EVENT_CENTRAL_APNEA = "Central Apnea"
    private const val EVE_OBSTRUCTIVE_ONSET_SECONDS = 3600.0
    private const val EVE_OBSTRUCTIVE_DURATION_SECONDS = 15.0
    private const val EVE_HYPOPNEA_ONSET_SECONDS = 7200.0
    private const val EVE_APNEA_ONSET_SECONDS = 9000.0
    private const val EVE_APNEA_DURATION_SECONDS = 8.0
    private const val EVE_UNKNOWN_ONSET_SECONDS = 10800.0
    private const val EVE_UNKNOWN_DURATION_SECONDS = 5.0
    private const val CSL_CENTRAL_ONSET_SECONDS = 5400.0
    private const val CSL_CENTRAL_DURATION_SECONDS = 12.0

    /* ---- 记录样本 ---- */

    /* PLD 记录 r:各信号按公式取数字值,样本数随信号定义 */
    fun pldRecord(r: Int, signals: List<FixtureSignal>): FixtureRecord = FixtureRecord(
        signals.map { signal -> ShortArray(signal.samplesPerRecord) { k -> pldDigital(signal.label, r, k).toShort() } },
    )

    /* PLD 各信号记录 r 样本 k 的数字值;未识别信号恒为 0 */
    private fun pldDigital(label: String, r: Int, k: Int): Int = pldDigitalFormulas[label]?.invoke(r, k) ?: 0

    private val pldDigitalFormulas: Map<String, (Int, Int) -> Int> =
        mapOf(
            "MaskPress.2s" to { r, _ -> PLD_MASK_PRESS_BASE + PLD_STEP_PER_RECORD * r },
            "Press.2s" to { r, k -> PLD_PRESS_BASE + PLD_STEP_PER_RECORD * r + k },
            "EprPress.2s" to { r, _ -> PLD_EPAP_BASE + PLD_STEP_PER_RECORD * r },
            "Leak.2s" to { r, _ -> PLD_LEAK_BASE + r },
            "RespRate.2s" to { r, _ -> PLD_RESP_RATE_BASE + PLD_RESP_RATE_STEP * r },
            "TidVol.2s" to { r, _ -> PLD_TIDAL_BASE + PLD_TIDAL_STEP * r },
            "MinVent.2s" to { r, _ -> PLD_MIN_VENT_BASE + PLD_MIN_VENT_STEP * r },
            "Snore.2s" to { r, _ -> PLD_SNORE_BASE + PLD_SNORE_STEP * r },
            "FlowLim.2s" to { r, _ -> PLD_FLOW_LIMIT_BASE + PLD_FLOW_LIMIT_STEP * r },
            S10SyntheticCardSignals.LABEL_CRC16 to { r, _ -> r },
        )

    /* BRP 记录 r:流量全文件连续递增(数字值即全文件样本序号),压力整条记录同值 */
    fun brpRecord(r: Int, signals: List<FixtureSignal>): FixtureRecord = FixtureRecord(
        signals.map { signal -> ShortArray(signal.samplesPerRecord) { k -> brpDigital(signal.label, r, k).toShort() } },
    )

    private fun brpDigital(label: String, r: Int, k: Int): Int = when (label) {
        S10SyntheticCardSignals.LABEL_FLOW_40MS -> r * BRP_SAMPLES_PER_RECORD + k
        S10SyntheticCardSignals.LABEL_PRESS_40MS -> BRP_PRESS_BASE + BRP_PRESS_STEP_PER_RECORD * r
        else -> r
    }

    /* SAD 记录 r:第二段脉率与血氧全为 -1,Crc16 恒为记录序号 */
    fun sadRecord(r: Int, signals: List<FixtureSignal>, missing: Boolean): FixtureRecord = FixtureRecord(
        signals.map { signal -> ShortArray(signal.samplesPerRecord) { sadDigital(signal.label, r, missing).toShort() } },
    )

    private fun sadDigital(label: String, r: Int, missing: Boolean): Int = when {
        missing && label != S10SyntheticCardSignals.LABEL_CRC16 -> -1
        label == S10SyntheticCardSignals.LABEL_PULSE_1S -> SAD_PULSE_BASE + r
        label == S10SyntheticCardSignals.LABEL_SPO2_1S -> SAD_SPO2_BASE + r
        else -> r
    }

    /* STR 的 MaskOn/MaskOff:10 个样本,首个为特征值其余 -1(读出缺失) */
    fun maskSamples(maskOn: Boolean): ShortArray {
        val first = if (maskOn) MASK_ON_DIGITAL else MASK_OFF_DIGITAL
        return ShortArray(MASK_SUMMARY_SAMPLES) { index -> if (index == 0) first.toShort() else -1 }
    }

    /* ---- 标注清单:每条记录一条标注 ---- */

    /* 第一段 EVE:事件标注,按选项追加未识别事件 */
    fun eveAnnotationLists(unknownEventText: String?): List<List<FixtureAnnotation>> {
        val base = listOf(
            listOf(FixtureAnnotation(0.0, 0.0, EVENT_RECORDING_STARTS)),
            listOf(FixtureAnnotation(EVE_OBSTRUCTIVE_ONSET_SECONDS, EVE_OBSTRUCTIVE_DURATION_SECONDS, EVENT_OBSTRUCTIVE_APNEA)),
            listOf(FixtureAnnotation(EVE_HYPOPNEA_ONSET_SECONDS, 0.0, EVENT_HYPOPNEA)),
            listOf(FixtureAnnotation(EVE_APNEA_ONSET_SECONDS, EVE_APNEA_DURATION_SECONDS, EVENT_APNEA)),
        )
        if (unknownEventText == null) {
            return base
        }
        val unknown = listOf(FixtureAnnotation(EVE_UNKNOWN_ONSET_SECONDS, EVE_UNKNOWN_DURATION_SECONDS, unknownEventText))
        return base + listOf(unknown)
    }

    /* 第一段 CSL:记录起点与中枢型呼吸暂停 */
    fun cslAnnotationLists(): List<List<FixtureAnnotation>> = listOf(
        listOf(FixtureAnnotation(0.0, 0.0, EVENT_RECORDING_STARTS)),
        listOf(FixtureAnnotation(CSL_CENTRAL_ONSET_SECONDS, CSL_CENTRAL_DURATION_SECONDS, EVENT_CENTRAL_APNEA)),
    )

    /* 第二段 EVE 与 CSL:只有记录起点标注 */
    fun secondSegmentAnnotationLists(): List<List<FixtureAnnotation>> = listOf(listOf(FixtureAnnotation(0.0, 0.0, EVENT_RECORDING_STARTS)))
}
