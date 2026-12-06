package com.chuckiefan.somnipap.cli

import com.chuckiefan.somnipap.cli.biz.action.DoctorCardAction
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/** doctor 卡侧体检:如实报告卡上各类型数据的日期范围 */
class DoctorCardActionTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `报告各类型数据的最早与最新日期`() {
        S10SyntheticCard.writeCard(tempDir, S10SyntheticCard.Options(nights = 2, idleDays = 0))
        val action = DoctorCardAction()

        val lines = action.render(tempDir)

        /* 类型按 FileKind 的枚举顺序(STR 是根目录文件,不在数据文件中);最早是第一夜的治疗日,最晚是第二夜第二段的次日时间戳 */
        assertThat(lines).hasSize(5)
        assertThat(lines.map { line -> line.substringBefore(" 卡上数据") }).containsExactly("PLD", "BRP", "SAD", "EVE", "CSL")
        lines.forEach { line ->
            assertThat(line).endsWith(" 卡上数据 2026-11-30 ~ 2026-12-02")
            assertThat(line).doesNotContain("过期").doesNotContain("保留期")
        }
    }

    @Test
    fun `目录不存在时给出提示`() {
        val lines = DoctorCardAction().render(tempDir.resolve("missing"))

        assertThat(lines.single()).contains("未找到可识别的数据文件")
    }

    @Test
    fun `空目录给出提示`() {
        val empty = Files.createDirectories(tempDir.resolve("empty"))
        val lines = DoctorCardAction().render(empty)

        assertThat(lines.single()).contains("未找到可识别的数据文件")
    }
}
