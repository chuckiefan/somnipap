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
import java.util.Locale

/**
 * 合成 S10 SD 卡:按格式事实底册的目录结构与文件命名拼装整卡数据,
 * 用于扫描、装配与 dry-run 的读取测试。
 *
 * 夹具约定(待真实样本实测校准):
 * - STR 每条记录携带该治疗日的汇总信号(标签用底册通用英文术语(EDFlib 以 US-ASCII 解码头文本,中文标签需字节级解码,待实测)),
 *   文件起始时刻为第一个治疗日的正午,每记录 86400 秒;
 * - PLD 每记录 2 秒,样本为确定序列;呼吸率信号带非同值物理量程,
 *   数字值 = 物理值 × 10,覆盖 EDF 量程换算路径;
 * - EVE/CSL 为纯标注 EDF+(无数据信号),事件文本用底册通用英文术语;
 * - 同名双通道"压力"出现两次,按出现顺序对应治疗压力与面罩压力;
 * - 目录名为治疗夜开始日期 yyyymmdd,各 .edf 带同名 .crc 占位文件。
 */
object S10SyntheticCard {
    /** 夹具设备序列号(STR 头录制附加字段内嵌 SRN=...) */
    const val SERIAL = "12345678"

    /** 夹具患者字段(EDF+ 完整四段形态,EDFlib 才接受) */
    private const val PATIENT = "PT-001 M 01-JAN-1980 Tester"

    /** 合成卡的第一个治疗日 */
    val FIRST_NIGHT: LocalDate = LocalDate.of(2026, 11, 30)

    /** 每夜分文件的产生时刻:21:30:05(正午之后,归属当日) */
    private val NIGHT_START_TIME: LocalDateTime = LocalDateTime.of(2026, 11, 30, 21, 30, 5)

    /** PLD 每夜的样本条数 */
    const val PLD_RECORDS = 6

    /** 漏气通道在记录 r 的期望物理值 */
    fun leakValue(r: Int): Double = 10.0 + r

    /** 治疗压力通道在记录 r 的期望物理值 */
    fun therapyPressureValue(r: Int): Double = 8.0 + r

    /** 面罩压力通道在记录 r 的期望物理值 */
    fun maskPressureValue(r: Int): Double = 40.0 + r

    /** 呼吸率通道在记录 r 的期望物理值(数字值 = 物理值 × 10) */
    fun respRateValue(r: Int): Double = 14.0 + r / 10.0

    /** AHI 汇总在夜序号 n 的期望值(数字值 = 物理值 × 2) */
    fun ahiValue(n: Int): Double = 4.5 + n

    /** 漏气中位数汇总在夜序号 n 的期望值(数字值 = 物理值 × 100) */
    fun leakMedianValue(n: Int): Double = 0.2 + n / 100.0

    /** 使用时长汇总在夜序号 n 的期望值(分钟) */
    fun maskOnMinutesValue(n: Int): Double = 420.0 + n

    /** 夹具的 PLD 信号定义:漏气、压力×2(同名双通道)、呼吸率(带量程) */
    private val pldSignals: List<FixtureSignal> =
        listOf(
            FixtureSignal(label = "Leak", unit = "L/min", samplesPerRecord = 1),
            FixtureSignal(label = "Pressure", unit = "cmH2O", samplesPerRecord = 1),
            FixtureSignal(label = "Pressure", unit = "cmH2O", samplesPerRecord = 1),
            FixtureSignal(
                label = "Resp Rate",
                unit = "bpm",
                samplesPerRecord = 1,
                physicalMinimum = 0.0,
                physicalMaximum = 40.0,
                digitalMinimum = 0,
                digitalMaximum = 400,
            ),
        )

    /** 夹具的 STR 信号定义:AHI(带量程)、漏气中位数(带量程)、使用时长 */
    private val strSignals: List<FixtureSignal> =
        listOf(
            FixtureSignal(
                label = "AHI",
                unit = "1/h",
                samplesPerRecord = 1,
                physicalMinimum = 0.0,
                physicalMaximum = 20.0,
                digitalMinimum = 0,
                digitalMaximum = 40,
            ),
            FixtureSignal(
                label = "Leak Median",
                unit = "L/min",
                samplesPerRecord = 1,
                physicalMinimum = 0.0,
                physicalMaximum = 2.0,
                digitalMinimum = 0,
                digitalMaximum = 200,
            ),
            FixtureSignal(label = "Mask On Minutes", unit = "min", samplesPerRecord = 1),
        )

    /** 合成卡选项 */
    data class Options(
        /** 治疗夜数量 */
        val nights: Int = 3,
        /** 追加到 PLD 的未识别信号标签;null 不追加 */
        val unknownSignalLabel: String? = null,
        /** 追加到 EVE 的未识别事件文本;null 不追加 */
        val unknownEventText: String? = null,
        /** 第一个治疗夜的 PLD 是否省略 .crc 文件(其余夜保留) */
        val missingCrcOnFirstNight: Boolean = false,
        /** 卡上不带 STR.edf(用于未识别设备场景) */
        val withoutStr: Boolean = false,
        /** STR.edf 的录制字段省略 SRN 序列号段(用于 STR 不可识别场景) */
        val strWithoutSerial: Boolean = false,
        /** 追加到 STR 的未识别汇总信号标签;null 不追加 */
        val unknownStrSignalLabel: String? = null,
        /** 追加一份次日 09:15 的 PLD 文件(正午之前,应归属第一个治疗日) */
        val morningPldAfterFirstNight: Boolean = false,
    )

    /** 在 root 写出一张合成卡 */
    fun writeCard(root: Path, options: Options = Options()) {
        Files.createDirectories(root.resolve("SETTINGS"))
        Files.write(root.resolve("Journal.dat"), ByteArray(0))
        Files.write(root.resolve("Identification.tgt"), ByteArray(0))

        if (!options.withoutStr) {
            writeStr(root, options)
        }
        repeat(options.nights) { n ->
            writeNight(root, n, options)
        }
        if (options.morningPldAfterFirstNight) {
            writeMorningPld(root)
        }
    }

    /* STR.edf:全卡唯一,nights 条每日记录,起始时刻为第一个治疗日正午 */
    private fun writeStr(root: Path, options: Options) {
        val records =
            (0 until options.nights).map { n ->
                val samples =
                    listOf(
                        shortArrayOf((ahiValue(n) * 2).toInt().toShort()),
                        shortArrayOf((leakMedianValue(n) * 100).toInt().toShort()),
                        shortArrayOf(maskOnMinutesValue(n).toInt().toShort()),
                    )
                FixtureRecord(
                    samples =
                    if (options.unknownStrSignalLabel != null) samples + shortArrayOf(0.toShort()) else samples,
                )
            }
        val start = FIRST_NIGHT.atTime(12, 0, 0)
        EdfFixtureWriter.write(
            FixtureSpec(
                path = root.resolve("STR.edf"),
                patient = PATIENT,
                recording = recordingOf(start, withSerial = !options.strWithoutSerial),
                reserved = "EDF+C",
                start = start,
                recordDurationSeconds = 86400,
                signals = strSignals(options),
                records = records,
            ),
        )
        Files.write(root.resolve("STR.crc"), ByteArray(0))
    }

    /* STR 信号定义:基础三信号,按选项追加未识别汇总信号 */
    private fun strSignals(options: Options): List<FixtureSignal> = if (options.unknownStrSignalLabel != null) {
        strSignals + FixtureSignal(label = options.unknownStrSignalLabel, unit = "x", samplesPerRecord = 1)
    } else {
        strSignals
    }

    /* 单个治疗夜的 DATALOG 文件:PLD、EVE、CSL,目录名与文件名时间戳按治疗夜开始时刻 */
    private fun writeNight(root: Path, nightIndex: Int, options: Options) {
        val nightStart = nightStart(nightIndex)
        val dateDir =
            Files.createDirectories(
                root.resolve("DATALOG").resolve(nightStart.toLocalDate().toString().replace("-", "")),
            )
        writePld(dateDir, nightStart, options)
        if (!(options.missingCrcOnFirstNight && nightIndex == 0)) {
            Files.write(dateDir.resolve("${stamp(nightStart)}_PLD.crc"), ByteArray(0))
        }
        writeAnnotationFile(dateDir.resolve("${stamp(nightStart)}_EVE.edf"), nightStart, eveAnnotations(options))
        writeAnnotationFile(dateDir.resolve("${stamp(nightStart)}_CSL.edf"), nightStart, cslAnnotations())
    }

    /* PLD:漏气/压力×2/呼吸率,确定样本序列;按选项追加未识别信号 */
    private fun writePld(dateDir: Path, nightStart: LocalDateTime, options: Options) {
        EdfFixtureWriter.write(
            FixtureSpec(
                path = dateDir.resolve("${stamp(nightStart)}_PLD.edf"),
                patient = PATIENT,
                recording = recordingOf(nightStart),
                reserved = "EDF+C",
                start = nightStart,
                recordDurationSeconds = 2,
                signals = pldSignals(options),
                records = pldRecords(options),
            ),
        )
    }

    /* PLD 信号定义:基础四信号,按选项追加未识别信号 */
    private fun pldSignals(options: Options): List<FixtureSignal> = if (options.unknownSignalLabel != null) {
        pldSignals + FixtureSignal(label = options.unknownSignalLabel, unit = "x", samplesPerRecord = 1)
    } else {
        pldSignals
    }

    /* PLD 样本序列:确定数值,未识别信号的样本以 0 占位 */
    private fun pldRecords(options: Options): List<FixtureRecord> = (0 until PLD_RECORDS).map { r ->
        val samples =
            listOf(
                shortArrayOf(leakValue(r).toInt().toShort()),
                shortArrayOf(therapyPressureValue(r).toInt().toShort()),
                shortArrayOf(maskPressureValue(r).toInt().toShort()),
                shortArrayOf((respRateValue(r) * 10).toInt().toShort()),
            )
        FixtureRecord(
            samples =
            if (options.unknownSignalLabel != null) samples + shortArrayOf(0.toShort()) else samples,
        )
    }

    /* EVE 基础标注:阻塞型呼吸暂停与低通气;按选项追加未识别事件文本 */
    private fun eveAnnotations(options: Options): List<FixtureAnnotation> {
        val events =
            listOf(
                FixtureAnnotation(onsetSeconds = 3600.0, durationSeconds = 15.0, text = "Obstructive Apnea"),
                FixtureAnnotation(onsetSeconds = 7200.0, durationSeconds = 10.0, text = "Hypopnea"),
            )
        return if (options.unknownEventText != null) {
            events + FixtureAnnotation(onsetSeconds = 10000.0, durationSeconds = 5.0, text = options.unknownEventText)
        } else {
            events
        }
    }

    /* CSL 基础标注:陈-施呼吸周期 */
    private fun cslAnnotations(): List<FixtureAnnotation> = listOf(
        FixtureAnnotation(onsetSeconds = 1800.0, durationSeconds = 30.0, text = "Cheyne-Stokes"),
    )

    /* 纯标注 EDF+(无数据信号)的通用写出:EVE 与 CSL 共用;同名 .crc 一并写出 */
    private fun writeAnnotationFile(edfPath: Path, nightStart: LocalDateTime, annotations: List<FixtureAnnotation>) {
        EdfFixtureWriter.write(
            FixtureSpec(
                path = edfPath,
                patient = PATIENT,
                recording = recordingOf(nightStart),
                reserved = "EDF+C",
                start = nightStart,
                recordDurationSeconds = 7200,
                signals = emptyList(),
                records =
                listOf(
                    FixtureRecord(samples = emptyList(), annotations = annotations),
                    FixtureRecord(samples = emptyList()),
                ),
            ),
        )
        Files.write(edfPath.resolveSibling(edfPath.fileName.toString().replace(".edf", ".crc")), ByteArray(0))
    }

    /* 次日 09:15 的 PLD:正午之前开始,装配应归属第一个治疗日 */
    private fun writeMorningPld(root: Path) {
        val morning = FIRST_NIGHT.plusDays(1).atTime(9, 15, 0)
        val dateDir = Files.createDirectories(root.resolve("DATALOG").resolve("20261201"))
        val signals =
            listOf(
                FixtureSignal(label = "Leak", unit = "L/min", samplesPerRecord = 1),
            )
        val records =
            (0 until 3).map { r ->
                FixtureRecord(samples = listOf(shortArrayOf((50 + r).toShort())))
            }
        EdfFixtureWriter.write(
            FixtureSpec(
                path = dateDir.resolve("20261201_091500_PLD.edf"),
                patient = PATIENT,
                recording = recordingOf(morning),
                reserved = "EDF+C",
                start = morning,
                recordDurationSeconds = 2,
                signals = signals,
                records = records,
            ),
        )
        Files.write(dateDir.resolve("20261201_091500_PLD.crc"), ByteArray(0))
    }

    /** EDF+ 录制子字段:Startdate 必须与文件头起始日期一致(EDFlib 校验),后接占位段;withSerial 为假时省略 SRN 序列号段 */
    private fun recordingOf(start: LocalDateTime, withSerial: Boolean = true): String {
        val month = start.month.name.take(3)
        val serialSegment = if (withSerial) " SRN=$SERIAL" else ""
        return "Startdate %02d-%s-%04d ADMINCODE TECHNICIAN EQUIPMENT$serialSegment"
            .format(Locale.ROOT, start.dayOfMonth, month, start.year)
    }

    /** 文件名时间戳:治疗夜开始时刻的 yyyymmdd_hhmmss */
    private fun stamp(nightStart: LocalDateTime): String = "%04d%02d%02d_%02d%02d%02d".format(
        Locale.ROOT,
        nightStart.year,
        nightStart.monthValue,
        nightStart.dayOfMonth,
        nightStart.hour,
        nightStart.minute,
        nightStart.second,
    )

    /* 治疗夜开始时刻:第一夜 21:30:05 加夜序号天 */
    private fun nightStart(nightIndex: Int): LocalDateTime = NIGHT_START_TIME.plusDays(nightIndex.toLong())

    /* 从文件名时间戳还原开始时刻(测试辅助) */
    fun startedAtOf(stamp: String): LocalDateTime = LocalDateTime.of(
        LocalDate.of(stamp.substring(0, 4).toInt(), stamp.substring(4, 6).toInt(), stamp.substring(6, 8).toInt()),
        LocalTime.of(stamp.substring(9, 11).toInt(), stamp.substring(11, 13).toInt(), stamp.substring(13, 15).toInt()),
    )
}
