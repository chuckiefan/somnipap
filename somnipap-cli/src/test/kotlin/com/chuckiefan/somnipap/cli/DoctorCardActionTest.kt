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

        val fresh = action.render(tempDir, LocalDate.of(2026, 12, 10)).single()
        val expiring = action.render(tempDir, LocalDate.of(2026, 12, 29)).single()
        val expired = action.render(tempDir, LocalDate.of(2027, 1, 5)).single()

        assertThat(fresh).contains("PLD").contains("距过期约 20 天").doesNotContain("即将过期")
        assertThat(expiring).contains("距过期约 1 天").contains("即将过期,请尽快导入")
        assertThat(expired).contains("已超出 30 天保留期 6 天").doesNotContain("即将过期")
    }

    @Test
    fun `卡目录不存在时给出提示而不是静默`() {
        val lines = DoctorCardAction().render(tempDir.resolve("missing"), LocalDate.of(2026, 12, 10))

        assertThat(lines.single()).contains("未找到可识别的数据文件")
    }

    @Test
    fun `各类型只报告卡上存在的数据`() {
        S10SyntheticCard.writeCard(tempDir, S10SyntheticCard.Options(nights = 2))

        val lines = DoctorCardAction().render(tempDir, LocalDate.of(2026, 12, 10))

        /* 合成卡不带 BRP 波形,只应出现 PLD 一行 */
        assertThat(lines).hasSize(1)
        assertThat(lines.single()).contains("PLD 卡上最新数据 2026-12-01")
    }
}
