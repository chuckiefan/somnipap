package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.resmed.biz.action.SdCardScanAction
import com.chuckiefan.somnipap.resmed.biz.wrapper.SdCardFileWrapper
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/** SD 卡扫描:根目录 STR、DATALOG 分夜数据文件、.crc 存在性与跳过清单 */
class SdCardScanTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `扫描出 STR 与分夜数据文件`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options())

        val result = SdCardScanAction(SdCardFileWrapper(card)).scan()

        val str = requireNotNull(result.strFile)
        assertThat(str.relativePath).isEqualTo("STR.edf")
        /* 真实卡上没有 STR.crc */
        assertThat(str.crcPresent).isFalse()
        /* 每夜 11 个数据文件:两段各 5 个,加 1 个零记录的空段 PLD */
        assertThat(result.dataFiles).hasSize(DATA_FILES)
        val firstNightPld =
            result.dataFiles.first {
                it.stamp.kind == FileKind.PLD && it.relativePath.contains("20261130_213005")
            }
        assertThat(firstNightPld.stamp.startedAt).isEqualTo(FIRST_SEGMENT_START)
        assertThat(firstNightPld.crcPresent).isTrue()
        /* 跳过清单:根目录两个非数据文件,其余是各数据文件的同名 .crc 占位 */
        assertThat(result.skippedFiles.filter { !it.endsWith(CRC_SUFFIX) })
            .containsExactlyInAnyOrder("Journal.dat", "Identification.tgt")
        assertThat(result.skippedFiles).allMatch { !it.endsWith(EDF_SUFFIX) }
    }

    @Test
    fun `crc 占位文件缺失的文件标记为缺失`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(missingCrcOnFirstNight = true))

        val result = SdCardScanAction(SdCardFileWrapper(card)).scan()

        val firstNightPlds = result.dataFiles.filter { it.stamp.kind == FileKind.PLD }
        assertThat(firstNightPlds.first { it.relativePath.contains("20261130_213005") }.crcPresent).isFalse()
        assertThat(firstNightPlds.first { it.relativePath.contains("20261201_081500") }.crcPresent).isTrue()
    }

    @Test
    fun `没有 STR 的目录不报 STR`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(withoutStr = true))

        val result = SdCardScanAction(SdCardFileWrapper(card)).scan()

        assertThat(result.strFile).isNull()
        assertThat(result.dataFiles).hasSize(DATA_FILES)
    }

    private companion object {
        /* 默认选项 3 夜,每夜 11 个数据文件 */
        const val DATA_FILES = 33

        const val EDF_SUFFIX = ".edf"
        const val CRC_SUFFIX = ".crc"

        val FIRST_SEGMENT_START = S10SyntheticCard.sessionDateOf(0).atTime(21, 30, 5)
    }
}
