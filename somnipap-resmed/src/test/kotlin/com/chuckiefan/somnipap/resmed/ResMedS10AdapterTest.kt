package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.core.spi.DeviceAdapterRegistry
import com.chuckiefan.somnipap.edf.testing.EdfFixtureWriter
import com.chuckiefan.somnipap.edf.testing.FixtureRecord
import com.chuckiefan.somnipap.edf.testing.FixtureSignal
import com.chuckiefan.somnipap.edf.testing.FixtureSpec
import com.chuckiefan.somnipap.resmed.api.sdk.ResMedS10Adapter
import com.chuckiefan.somnipap.resmed.biz.exceptions.StrReadException
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate

/** 适配器门面:设备识别、全卡装配、正午切分归组、闲置日与未识别标签汇总 */
class ResMedS10AdapterTest {
    @TempDir
    lateinit var tempDir: Path

    private val adapter = ResMedS10Adapter()

    @Test
    fun `合成卡识别出设备与序列号`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1))

        val device = adapter.detect(card)

        assertThat(device).isNotNull()
        assertThat(requireNotNull(device).serialNumber).isEqualTo(S10SyntheticCard.SERIAL)
        assertThat(requireNotNull(device).brand).isEqualTo("ResMed")
    }

    @Test
    fun `没有 STR 的目录不识别`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1, withoutStr = true))

        assertThat(adapter.detect(card)).isNull()
    }

    @Test
    fun `读不出序列号的卡不识别`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1, strWithoutSerial = true))

        /* STR 存在但缺序列号是解析失败(区别于"卡上没有 STR"的不识别),不给设备信息 */
        assertThatThrownBy { adapter.detect(card) }
            .isInstanceOf(StrReadException::class.java)
            .hasMessageContaining("缺少序列号")
    }

    @Test
    fun `SPI 注册表能发现 ResMed 适配器`() {
        assertThat(DeviceAdapterRegistry.loadAll().map { it.brand }).contains("ResMed")

        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1))
        val resolved = DeviceAdapterRegistry.resolve(card)
        assertThat(resolved).isNotNull()
        assertThat(requireNotNull(resolved).adapter).isInstanceOf(ResMedS10Adapter::class.java)
        assertThat(requireNotNull(resolved).device.serialNumber).isEqualTo(S10SyntheticCard.SERIAL)
    }

    @Test
    fun `全卡装配按治疗夜归组`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options())

        val inventory = adapter.readCardInventory(card)

        /* 清单头的设备标识取自 STR 的序列号 */
        assertThat(inventory.device.serialNumber).isEqualTo(S10SyntheticCard.SERIAL)
        assertThat(inventory.device.brand).isEqualTo("ResMed")
        assertThat(inventory.sessions).hasSize(NIGHTS)
        val first = inventory.sessions[0]
        assertThat(first.session.sessionDate).isEqualTo(S10SyntheticCard.sessionDateOf(0))
        assertThat(first.summary?.ahi).isCloseTo(S10SyntheticCard.ahi(0), within(WITHIN))
        assertThat(first.settings?.minPressure).isCloseTo(S10SyntheticCard.minPressure(0), within(WITHIN))
        /* 11 个数据文件加 1 个 STR 条目 */
        assertThat(first.files).hasSize(FILES_PER_NIGHT)
        assertThat(first.files.map { it.kind }).contains(FileKind.STR)
        /* 两段 PLD 9 序列 ×2 + 两段 BRP 2 ×2 + 两段 SAD 2 ×2;空段 PLD 不产生 */
        assertThat(first.trends).hasSize(TRENDS_PER_NIGHT)
        assertThat(first.events).hasSize(EVENTS_PER_NIGHT)
        assertThat(first.unknownLabels).isEmpty()
        assertThat(inventory.idleSessionDates).containsExactly(S10SyntheticCard.sessionDateOf(NIGHTS))
    }

    @Test
    fun `没有闲置治疗日时清单为空`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(idleDays = 0))

        val inventory = adapter.readCardInventory(card)

        assertThat(inventory.idleSessionDates).isEmpty()
    }

    @Test
    fun `STR 记录乱序时闲置治疗日仍升序`() {
        val first = S10SyntheticCard.FIRST_NIGHT
        val card = tempDir.resolve("card")
        /* Date 信号故意乱序(晚、早、中)给出三个治疗日;使用时长全为 0,全部闲置 */
        writeIdleOnlyStr(card, listOf(first.plusDays(2), first, first.plusDays(1)))

        val inventory = adapter.readCardInventory(card)

        assertThat(inventory.sessions).isEmpty()
        /* 内容与顺序:组装时显式排序的升序清单,而非 STR 记录顺序 */
        assertThat(inventory.idleSessionDates).containsExactly(first, first.plusDays(1), first.plusDays(2))
    }

    @Test
    fun `跨正午的早晨文件归属前一日`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 2, morningPldAfterFirstNight = true))

        val inventory = adapter.readCardInventory(card)

        /* 早晨文件按正午切分归入第一夜 */
        assertThat(inventory.sessions[0].files).hasSize(FILES_PER_NIGHT + 1)
        assertThat(inventory.sessions[0].files.map { it.path }).contains(MORNING_PLD_PATH)
        assertThat(inventory.sessions[0].trends).hasSize(TRENDS_PER_NIGHT + PLD_SERIES)
        assertThat(inventory.sessions[1].files).hasSize(FILES_PER_NIGHT)
    }

    @Test
    fun `未识别标签跨文件汇总到所属夜`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(
            card,
            S10SyntheticCard.Options(nights = 2, unknownSignalLabel = "Foo", unknownEventText = "Snore"),
        )

        val inventory = adapter.readCardInventory(card)

        inventory.sessions.forEach { session ->
            /* 每夜 3 条:两个有记录的 PLD(第一段、第二段)各一条信号标签,加一条事件文本;空段文件不产生 */
            assertThat(session.unknownLabels).hasSize(UNKNOWN_PER_NIGHT)
            assertThat(session.unknownLabels.map { it.kind }).containsExactlyInAnyOrder(
                UnknownLabelKind.SIGNAL,
                UnknownLabelKind.SIGNAL,
                UnknownLabelKind.EVENT,
            )
            assertThat(session.unknownLabels.map { it.sourceFile }.distinct()).hasSize(UNKNOWN_PER_NIGHT)
        }
    }

    @Test
    fun `连续 30 夜合成卡全部解析成功且日期连续`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = LONG_NIGHTS, idleDays = 0))

        val inventory = adapter.readCardInventory(card)

        assertThat(inventory.sessions).hasSize(LONG_NIGHTS)
        assertThat(inventory.sessions.map { it.session.sessionDate })
            .isEqualTo((0 until LONG_NIGHTS).map { S10SyntheticCard.sessionDateOf(it) })
        assertThat(inventory.sessions.map { it.events.size }.distinct()).containsExactly(EVENTS_PER_NIGHT)
    }

    /* ---- 手写仅含 STR 的卡:最小信号集(Date 与 Duration),量程取夹具同款 ---- */

    /* 写一个只有根目录 STR.edf 的卡:各条记录的 Date 按给定顺序,使用时长全为数字 0(闲置) */
    private fun writeIdleOnlyStr(card: Path, dates: List<LocalDate>) {
        Files.createDirectories(card)
        val signals = listOf(dateSignal(), durationSignal())
        val records =
            dates.map { day ->
                FixtureRecord(
                    listOf(
                        ShortArray(1) { day.toEpochDay().toInt().toShort() },
                        ShortArray(1) { IDLE_DURATION_DIGITAL.toShort() },
                    ),
                )
            }
        EdfFixtureWriter.write(
            FixtureSpec(
                path = card.resolve("STR.edf"),
                patient = "X X X X",
                recording = "Startdate X X X SRN=${S10SyntheticCard.SERIAL}",
                reserved = "EDF",
                start = S10SyntheticCard.FIRST_NIGHT.atTime(12, 0),
                recordDurationSeconds = STR_RECORD_DURATION_SECONDS,
                signals = signals,
                records = records,
            ),
        )
    }

    /* Date 信号:0..24836 ↔ 0..24836(值为距 1970-01-01 的天数) */
    private fun dateSignal(): FixtureSignal = FixtureSignal(
        "Date",
        unit = "",
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 24836.0,
        digitalMinimum = 0,
        digitalMaximum = 24836,
    )

    /* 使用时长信号(Duration):0..1440 ↔ 0..1440;数字 0 读出 0 分钟,不构成有使用的夜 */
    private fun durationSignal(): FixtureSignal = FixtureSignal(
        "Duration",
        unit = "min.",
        samplesPerRecord = 1,
        physicalMinimum = 0.0,
        physicalMaximum = 1440.0,
        digitalMinimum = 0,
        digitalMaximum = 1440,
    )

    private companion object {
        const val NIGHTS = 3
        const val LONG_NIGHTS = 30

        /* 每夜:11 个数据文件(两段各 5 个加 1 个空段 PLD)加 1 个 STR 条目 */
        const val FILES_PER_NIGHT = 12

        /* 每夜趋势序列:两段 PLD 各 9、两段 BRP 各 2、两段 SAD 各 2 */
        const val TRENDS_PER_NIGHT = 26
        const val PLD_SERIES = 9

        /* 每夜事件:EVE 3 个加 CSL 1 个 */
        const val EVENTS_PER_NIGHT = 4

        /* 每夜未识别标签:两个有记录的 PLD 加第一段 EVE */
        const val UNKNOWN_PER_NIGHT = 3

        const val WITHIN = 1e-9

        /* 手写 STR 的记录时长与闲置使用时长数字值 */
        const val STR_RECORD_DURATION_SECONDS = 86400L
        const val IDLE_DURATION_DIGITAL = 0

        /* 第一夜目录里次日早晨时间戳的 PLD(正午切分归第一夜) */
        const val MORNING_PLD_PATH = "DATALOG/20261130/20261201_091500_PLD.edf"
    }
}
