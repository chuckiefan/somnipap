package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.resmed.biz.DatalogFileName
import com.chuckiefan.somnipap.resmed.biz.NoonSplit
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

/** DATALOG 文件名时间戳解析与治疗日正午切分归属 */
class DatalogFileNameAndNoonSplitTest {
    @Test
    fun `数据文件名解析出开始时刻与类型`() {
        val parsed = DatalogFileName.parse("20260601_213005_PLD.edf")
        assertThat(parsed).isNotNull()
        assertThat(parsed!!.startedAt).isEqualTo(LocalDateTime.of(2026, 6, 1, 21, 30, 5))
        assertThat(parsed.kind).isEqualTo(FileKind.PLD)
    }

    @Test
    fun `全类型缩写均可解析`() {
        FileKind.entries.forEach { kind ->
            val name = "20260601_120000_$kind.edf"
            assertThat(DatalogFileName.parse(name)!!.kind).isEqualTo(kind)
        }
    }

    @Test
    fun `非数据文件名返回 null`() {
        assertThat(DatalogFileName.parse("Settings.edf")).isNull()
        assertThat(DatalogFileName.parse("20260601_PLD.edf")).isNull()
        assertThat(DatalogFileName.parse("20260601_213005_XXX.edf")).isNull()
        assertThat(DatalogFileName.parse("20260601_213005_PLD.crc")).isNull()
    }

    @Test
    fun `数字合式但日历无效的文件名返回 null 不崩溃`() {
        assertThat(DatalogFileName.parse("20260230_213005_PLD.edf")).isNull()
        assertThat(DatalogFileName.parse("20261301_213005_PLD.edf")).isNull()
        assertThat(DatalogFileName.parse("20260601_250005_PLD.edf")).isNull()
        assertThat(DatalogFileName.parse("20260601_216100_PLD.edf")).isNull()
    }

    @Test
    fun `正午及之后开始的文件归属当日`() {
        val startedAt = LocalDateTime.of(2026, 6, 1, 12, 0, 0)
        assertThat(NoonSplit.sessionDateOf(startedAt)).isEqualTo(java.time.LocalDate.of(2026, 6, 1))
    }

    @Test
    fun `正午之前开始的文件归属前一日`() {
        val startedAt = LocalDateTime.of(2026, 6, 2, 9, 15, 0)
        assertThat(NoonSplit.sessionDateOf(startedAt)).isEqualTo(java.time.LocalDate.of(2026, 6, 1))
    }
}
