package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.resmed.biz.action.SdCardScanAction
import com.chuckiefan.somnipap.resmed.biz.wrapper.SdCardFileWrapper
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDateTime

/** SD 卡扫描:根目录 STR、DATALOG 分夜文件与 .crc 存在性 */
class SdCardScanTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `扫描合成卡找到 STR 与全部分夜数据文件`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 3))

        val result = SdCardScanAction(SdCardFileWrapper(card)).scan()

        assertThat(result.strFile).isNotNull()
        assertThat(result.strFile!!.relativePath).isEqualTo("STR.edf")
        assertThat(result.strFile!!.crcPresent).isTrue()

        assertThat(result.dataFiles).hasSize(9)
        val firstPld =
            result.dataFiles.first {
                it.stamp.kind == FileKind.PLD && it.relativePath.contains("20261130")
            }
        assertThat(firstPld.stamp.startedAt).isEqualTo(LocalDateTime.of(2026, 11, 30, 21, 30, 5))
        assertThat(firstPld.crcPresent).isTrue()
    }

    @Test
    fun `crc 占位文件缺失的文件标记为缺失`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 2, missingCrcOnFirstNight = true))

        val result = SdCardScanAction(SdCardFileWrapper(card)).scan()

        val firstNightPlds = result.dataFiles.filter { it.stamp.kind == FileKind.PLD }
        assertThat(firstNightPlds.first { it.relativePath.contains("20261130") }.crcPresent).isFalse()
        assertThat(firstNightPlds.first { it.relativePath.contains("20261201") }.crcPresent).isTrue()
    }

    @Test
    fun `非数据文件计入跳过清单`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1))

        val result = SdCardScanAction(SdCardFileWrapper(card)).scan()

        assertThat(result.skippedFiles).contains("Journal.dat", "Identification.tgt", "STR.crc")
        assertThat(result.skippedFiles).allMatch { !it.endsWith(".edf") }
    }

    @Test
    fun `没有 STR 文件的目录扫描后 STR 为空`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(nights = 1, withoutStr = true))

        val result = SdCardScanAction(SdCardFileWrapper(card)).scan()

        assertThat(result.strFile).isNull()
        assertThat(result.dataFiles).hasSize(3)
    }
}
