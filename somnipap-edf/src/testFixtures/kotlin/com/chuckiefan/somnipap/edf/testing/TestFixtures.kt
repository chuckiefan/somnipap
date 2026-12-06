package com.chuckiefan.somnipap.edf.testing

import java.nio.file.Path
import java.time.LocalDateTime

/**
 * 测试用标准夹具:两个程序合成文件,样本值为已知序列,
 * 读取测试的期望值全部由此独立计算,不经过被测代码。
 */
object TestFixtures {
    /** 标准夹具的录制起始时刻 */
    val START: LocalDateTime = LocalDateTime.of(2026, 11, 30, 12, 0, 0)

    /** 信号 Flow:每记录 4 个样本,记录 r 索引 i 的数字值为 r×4+i(0..19) */
    const val FLOW_PER_RECORD = 4

    /** 信号 Pressure:每记录 2 个样本,记录 r 索引 i 的数字值为 100+r×2+i(100..109) */
    const val PRESSURE_PER_RECORD = 2

    const val RECORDS = 5

    /** Flow 信号在记录 r 的期望数字值序列 */
    fun flowSamples(r: Int): ShortArray = ShortArray(FLOW_PER_RECORD) { i -> (r * FLOW_PER_RECORD + i).toShort() }

    /** Pressure 信号在记录 r 的期望数字值序列 */
    fun pressureSamples(r: Int): ShortArray = ShortArray(PRESSURE_PER_RECORD) { i -> (100 + r * PRESSURE_PER_RECORD + i).toShort() }

    /** 全文件 Flow 的期望数字值(按记录顺序拼接) */
    fun flowAll(): List<Double> = (0 until RECORDS).flatMap { r -> flowSamples(r).map { it.toDouble() } }

    /** 写普通 EDF:2 信号(Flow 4/记录、Pressure 2/记录)× 5 记录 × 1 秒 */
    fun writePlainEdf(path: Path) {
        val signals =
            listOf(
                FixtureSignal(label = "Flow", unit = "L/s", samplesPerRecord = FLOW_PER_RECORD),
                FixtureSignal(label = "Pressure", unit = "cmH2O", samplesPerRecord = PRESSURE_PER_RECORD),
            )
        val records =
            (0 until RECORDS).map { r ->
                FixtureRecord(samples = listOf(flowSamples(r), pressureSamples(r)))
            }
        EdfFixtureWriter.write(plainSpec(path, signals, records))
    }

    /**
     * 写 EDF+:1 数据信号(Spo2 2/记录)× 10 记录 × 1 秒,
     * 附 3 条标注:起始 2s/时长 20s"Apnea"、起始 25s/无时长"Snore"、起始 95.5s/时长 3s"Arousal"。
     */
    fun writeEdfPlus(path: Path) {
        val records =
            (0 until 10).map { r ->
                val annotations =
                    when (r) {
                        0 -> listOf(FixtureAnnotation(onsetSeconds = 2.0, durationSeconds = 20.0, text = "Apnea"))
                        1 -> listOf(FixtureAnnotation(onsetSeconds = 25.0, text = "Snore"))
                        9 -> listOf(FixtureAnnotation(onsetSeconds = 95.5, durationSeconds = 3.0, text = "Arousal"))
                        else -> emptyList()
                    }
                FixtureRecord(samples = listOf(ShortArray(2) { i -> (r * 2 + i).toShort() }), annotations = annotations)
            }
        EdfFixtureWriter.write(plusSpec(path, records))
    }

    /**
     * 写带非默认物理量程的普通 EDF:数字值 -100/0/100 映射物理值 -10/0/10,
     * 用于验证物理量程换算与预滤波等子头字段。
     */
    fun writeScalingEdf(path: Path) {
        EdfFixtureWriter.write(scalingSpec(path))
    }

    /**
     * 写量程为 0..100 的单信号普通 EDF,四条记录的数字值依次为 -1(哨兵)、0、50、101(越界),
     * 用于验证越出量程的样本读出 NaN。
     */
    fun writeRangingEdf(path: Path) {
        val signal =
            FixtureSignal(
                label = "Leak",
                unit = "L/s",
                samplesPerRecord = 1,
                physicalMinimum = 0.0,
                physicalMaximum = 2.0,
                digitalMinimum = 0,
                digitalMaximum = 100,
            )
        val records = listOf(-1, 0, 50, 101).map { FixtureRecord(samples = listOf(shortArrayOf(it.toShort()))) }
        EdfFixtureWriter.write(plainSpec(path, listOf(signal), records))
    }

    /** Crc16 信号:16 位数字全幅,物理值等于数字值 */
    fun crc16Signal(): FixtureSignal = FixtureSignal(
        label = "Crc16",
        unit = "",
        samplesPerRecord = 1,
        physicalMinimum = -32768.0,
        physicalMaximum = 32767.0,
        digitalMinimum = -32768,
        digitalMaximum = 32767,
    )

    /* 普通夹具的写出定义:公共头部字段在此归一 */
    private fun plainSpec(path: Path, signals: List<FixtureSignal>, records: List<FixtureRecord>): FixtureSpec = FixtureSpec(
        path = path,
        patient = "FIXTURE PATIENT",
        recording = "FIXTURE RECORDING",
        reserved = null,
        start = START,
        recordDurationSeconds = 1,
        signals = signals,
        records = records,
    )

    /* EDF+ 夹具的写出定义 */
    private fun plusSpec(path: Path, records: List<FixtureRecord>): FixtureSpec = FixtureSpec(
        path = path,
        patient = "PT-001 M 01-JAN-1980 Tester",
        recording = "Startdate 30-NOV-2026 ADMINCODE TECHNICIAN EQUIPMENT SRN=123456",
        reserved = "EDF+C",
        start = START,
        recordDurationSeconds = 1,
        signals = listOf(FixtureSignal(label = "Spo2", unit = "%", samplesPerRecord = 2)),
        records = records,
    )

    /** 量程夹具的信号定义:数字值 -100/0/100 映射物理值 -10/0/10 */
    private fun scalingSignal(): FixtureSignal = FixtureSignal(
        label = "Scal",
        unit = "degC",
        samplesPerRecord = 1,
        physicalMinimum = -10.0,
        physicalMaximum = 10.0,
        digitalMinimum = -100,
        digitalMaximum = 100,
        transducer = "thermistor",
        preFiltering = "HP:0.1Hz",
    )

    /* 量程夹具的写出定义 */
    private fun scalingSpec(path: Path): FixtureSpec = FixtureSpec(
        path = path,
        patient = "FIXTURE PATIENT",
        recording = "FIXTURE RECORDING",
        reserved = null,
        start = START,
        recordDurationSeconds = 1,
        signals = listOf(scalingSignal()),
        records =
        listOf(
            FixtureRecord(samples = listOf(shortArrayOf(-100))),
            FixtureRecord(samples = listOf(shortArrayOf(0))),
            FixtureRecord(samples = listOf(shortArrayOf(100))),
        ),
    )
}
