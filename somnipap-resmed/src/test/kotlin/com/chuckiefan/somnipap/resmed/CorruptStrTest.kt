package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.resmed.biz.exceptions.StrReadException
import com.chuckiefan.somnipap.resmed.biz.manager.CardInventoryManager
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/** STR.edf 存在但不可用时要报解析失败,不能混入"卡上没有 STR"的未识别结果 */
class CorruptStrTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `损坏的 STR 报解析失败`() {
        Files.write(tempDir.resolve("STR.edf"), "not-an-edf".toByteArray())

        assertThatThrownBy { CardInventoryManager().buildInventory(tempDir, "ResMed") }
            .isInstanceOf(StrReadException::class.java)
            .hasMessageContaining("无法解析")
    }

    @Test
    fun `缺少序列号的 STR 报解析失败`() {
        S10SyntheticCard.writeCard(tempDir, S10SyntheticCard.Options(nights = 1, strWithoutSerial = true))

        assertThatThrownBy { CardInventoryManager().buildInventory(tempDir, "ResMed") }
            .isInstanceOf(StrReadException::class.java)
            .hasMessageContaining("缺少序列号")
    }

    @Test
    fun `设备识别对损坏的 STR 同样报解析失败`() {
        Files.write(tempDir.resolve("STR.edf"), "not-an-edf".toByteArray())

        assertThatThrownBy { CardInventoryManager().detectDevice(tempDir, "ResMed") }
            .isInstanceOf(StrReadException::class.java)
            .hasMessageContaining("无法解析")
    }

    @Test
    fun `卡上没有 STR 时识别与清单都按不属于本系列处理`() {
        S10SyntheticCard.writeCard(tempDir, S10SyntheticCard.Options(nights = 1, withoutStr = true))

        assertThat(CardInventoryManager().detectDevice(tempDir, "ResMed")).isNull()
        assertThat(CardInventoryManager().buildInventory(tempDir, "ResMed")).isNull()
    }
}
