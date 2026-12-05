package com.chuckiefan.somnipap.cli

import com.chuckiefan.somnipap.cli.biz.action.DoctorCardAction
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDate

/** doctor 卡侧体检:PLD 卡上保留 30 天,临近过期与已超出保留期分别提示 */
class DoctorCardActionTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `临近过期与已超出保留期分别提示`() {
        S10SyntheticCard.writeCard(tempDir, S10SyntheticCard.Options(nights = 1))
        val action = DoctorCardAction()

        /* 新夹具的第二段与空段文件落到次日,PLD 最新数据是第一夜次日(2026-12-01) */
        val fresh = pldLine(action.render(tempDir, LocalDate.of(2026, 12, 10)))
        val expiring = pldLine(action.render(tempDir, LocalDate.of(2026, 12, 29)))
        val expired = pldLine(action.render(tempDir, LocalDate.of(2027, 1, 5)))

        assertThat(fresh).contains("PLD").contains("距过期约 21 天").doesNotContain("即将过期")
        assertThat(expiring).contains("距过期约 2 天").contains("即将过期,请尽快导入")
        assertThat(expired).contains("已超出 30 天保留期 5 天").doesNotContain("即将过期")
    }

    @Test
    fun `卡目录不存在时给出提示而不是静默`() {
        val lines = DoctorCardAction().render(tempDir.resolve("missing"), LocalDate.of(2026, 12, 10))

        assertThat(lines.single()).contains("未找到可识别的数据文件")
    }

    @Test
    fun `各类型报告卡上存在的最新数据`() {
        S10SyntheticCard.writeCard(tempDir, S10SyntheticCard.Options(nights = 2))

        val lines = DoctorCardAction().render(tempDir, LocalDate.of(2026, 12, 10))

        /* 新夹具含 PLD 与 BRP;保留期提醒只收录这两类,不出现 SAD。第二夜的分段文件落到次日 */
        assertThat(lines).hasSize(2)
        assertThat(pldLine(lines)).contains("PLD 卡上最新数据 ${S10SyntheticCard.sessionDateOf(2)}")
        assertThat(brpLine(lines)).contains("BRP 卡上最新数据 ${S10SyntheticCard.sessionDateOf(2)}")
        assertThat(lines.none { it.startsWith("SAD") }).isTrue()
    }

    /* 渲染行里的 PLD 一行 */
    private fun pldLine(lines: List<String>): String = lines.first { it.contains("PLD 卡上最新数据") }

    /* 渲染行里的 BRP 一行 */
    private fun brpLine(lines: List<String>): String = lines.first { it.contains("BRP 卡上最新数据") }
}
