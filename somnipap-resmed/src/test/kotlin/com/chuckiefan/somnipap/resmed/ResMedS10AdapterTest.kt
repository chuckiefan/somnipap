package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.core.spi.DeviceAdapterRegistry
import com.chuckiefan.somnipap.resmed.api.sdk.ResMedS10Adapter
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDate

/** 适配器门面:设备识别、全卡装配、正午切分归组与未识别标签汇总 */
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
        assertThat(device!!.serialNumber).isEqualTo(S10SyntheticCard.SERIAL)
        assertThat(device.brand).isEqualTo("ResMed")
    }

    @Test
    fun `没有 STR 的目录不识别`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1, withoutStr = true))

        assertThat(adapter.detect(card)).isNull()
    }

    @Test
    fun `全卡装配按治疗夜归组且汇总值与事件齐全`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 2))

        val inventory = adapter.readCardInventory(card)

        assertThat(inventory.device.serialNumber).isEqualTo(S10SyntheticCard.SERIAL)
        assertThat(inventory.sessions).hasSize(2)
        val first = inventory.sessions[0]
        assertThat(first.session.sessionDate).isEqualTo(LocalDate.of(2026, 11, 30))
        assertThat(first.summary!!.ahi!!).isCloseTo(S10SyntheticCard.ahiValue(0), org.assertj.core.data.Offset.offset(1e-9))
        assertThat(first.trends).hasSize(4)
        assertThat(first.events).hasSize(3)
        assertThat(first.events.map { it.type }).contains(
            RespiratoryEventType.OBSTRUCTIVE_APNEA,
            RespiratoryEventType.HYPOPNEA,
            RespiratoryEventType.CHEYNE_STOKES,
        )
        assertThat(first.unknownLabels).isEmpty()
        assertThat(first.files.map { it.kind }).containsExactlyInAnyOrder(
            com.chuckiefan.somnipap.core.inventory.FileKind.STR,
            com.chuckiefan.somnipap.core.inventory.FileKind.PLD,
            com.chuckiefan.somnipap.core.inventory.FileKind.EVE,
            com.chuckiefan.somnipap.core.inventory.FileKind.CSL,
        )
    }

    @Test
    fun `跨正午的早晨文件归属前一日`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(
            card,
            S10SyntheticCard.Options(nights = 2, morningPldAfterFirstNight = true),
        )

        val inventory = adapter.readCardInventory(card)

        val first = inventory.sessions[0]
        assertThat(first.session.sessionDate).isEqualTo(LocalDate.of(2026, 11, 30))
        assertThat(first.files.map { it.path }).contains("DATALOG/20261201/20261201_091500_PLD.edf")
    }

    @Test
    fun `未识别标签跨文件汇总到对应夜`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(
            card,
            S10SyntheticCard.Options(nights = 2, unknownSignalLabel = "Mystery Signal", unknownEventText = "Mystery Event"),
        )

        val inventory = adapter.readCardInventory(card)

        assertThat(inventory.sessions[0].unknownLabels.map { it.kind }).contains(
            UnknownLabelKind.SIGNAL,
            UnknownLabelKind.EVENT,
        )
        /* 未识别信号与事件文本加在每一夜的同名文件上,各夜都应报告 */
        assertThat(inventory.sessions[1].unknownLabels.map { it.kind }).contains(
            UnknownLabelKind.SIGNAL,
            UnknownLabelKind.EVENT,
        )
    }

    @Test
    fun `连续 30 夜合成卡全部解析成功且日期连续`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 30))

        val inventory = adapter.readCardInventory(card)

        assertThat(inventory.sessions).hasSize(30)
        val dates = inventory.sessions.map { it.session.sessionDate }
        assertThat(dates).isEqualTo((0L until 30).map { LocalDate.of(2026, 11, 30).plusDays(it) })
        assertThat(inventory.sessions.all { it.summary != null }).isTrue()
        assertThat(inventory.sessions.all { it.trends.isNotEmpty() }).isTrue()
    }

    @Test
    fun `SPI 注册表能发现 ResMed 适配器`() {
        assertThat(DeviceAdapterRegistry.loadAll().map { it.brand }).contains("ResMed")

        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1))
        val resolved = DeviceAdapterRegistry.resolve(card)
        assertThat(resolved).isNotNull()
        assertThat(resolved!!.adapter).isInstanceOf(ResMedS10Adapter::class.java)
        assertThat(resolved.device.serialNumber).isEqualTo(S10SyntheticCard.SERIAL)
    }
}
