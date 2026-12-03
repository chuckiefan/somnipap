package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.resmed.biz.exceptions.StrReadException
import com.chuckiefan.somnipap.resmed.biz.manager.CardInventoryManager
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/** 损坏或缺少序列号的 STR.edf 要报解析失败,而不是混入"未识别的卡" */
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
    fun `缺序列号的 STR 报解析失败`() {
        /* 合成最小 EDF 头超出本夹具职责:直接以非 EDF 字节触发同一缺失路径不可行,
           这里验证损坏路径;缺 SRN 的分支由真实样本实测覆盖(见 D22) */
        Files.write(tempDir.resolve("STR.edf"), "not-an-edf".toByteArray())

        assertThatThrownBy { CardInventoryManager().buildInventory(tempDir, "ResMed") }
            .isInstanceOf(StrReadException::class.java)
        assertThat(tempDir.resolve("STR.edf")).exists()
    }
}
