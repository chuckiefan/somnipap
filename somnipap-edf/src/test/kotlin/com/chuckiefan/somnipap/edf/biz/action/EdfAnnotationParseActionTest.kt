package com.chuckiefan.somnipap.edf.biz.action

import com.chuckiefan.somnipap.edf.biz.exceptions.EdfReadException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

/** EDF+ 标注记录(TAL)解析:时间基准标注、标注清单与不合式记录的拒收 */
class EdfAnnotationParseActionTest {
    private val action = EdfAnnotationParseAction()

    @Test
    fun `时间基准标注之后的标注按顺序列出`() {
        val record = tal(TIMEKEEPING) + tal("+3600${DURATION_MARK}10${MARK}Obstructive Apnea") + tal("+7200${MARK}Snore")

        val annotations = action.parse(record)

        assertThat(annotations).hasSize(2)
        assertThat(annotations[0].onsetSeconds).isEqualTo(3600.0)
        assertThat(annotations[0].durationSeconds).isEqualTo(10.0)
        assertThat(annotations[0].text).isEqualTo("Obstructive Apnea")
        assertThat(annotations[1].onsetSeconds).isEqualTo(7200.0)
        assertThat(annotations[1].durationSeconds).isNull()
        assertThat(annotations[1].text).isEqualTo("Snore")
    }

    @Test
    fun `记录没有标注时返回空清单`() {
        assertThat(action.parse(ByteArray(8))).isEmpty()
    }

    @Test
    fun `记录的首条标注带文本时拒收`() {
        /* 首条带文本就不是时间基准标注,不能被当作时间基准丢弃 */
        assertThatThrownBy { action.parse(tal("+0${MARK}Obstructive Apnea")) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("首条标注不是时间基准标注")
    }

    @Test
    fun `记录的首条标注带时长时拒收`() {
        assertThatThrownBy { action.parse(tal("+0${DURATION_MARK}10$MARK$MARK") + tal("+5${MARK}Snore")) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("首条标注不是时间基准标注")
    }

    @Test
    fun `标注的起始时刻不是有限数字时拒收`() {
        assertThatThrownBy { action.parse(tal("+NaN$MARK$MARK") + tal("+5${MARK}Snore")) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("起始 不是数字")
    }

    @Test
    fun `标注的时长不是有限数字时拒收`() {
        assertThatThrownBy { action.parse(tal(TIMEKEEPING) + tal("+5${DURATION_MARK}Infinity${MARK}Snore")) }
            .isInstanceOf(EdfReadException::class.java)
            .hasMessageContaining("时长 不是数字")
    }

    /* 一句 TAL:以 0x00 结尾;控制字节按单字节落盘 */
    private fun tal(sentence: String): ByteArray = (sentence + '\u0000').toByteArray(Charsets.ISO_8859_1)

    private companion object {
        /* TAL 控制字节:0x14 分隔,0x15 时长 */
        const val MARK = "\u0014"
        const val DURATION_MARK = "\u0015"

        /* S10 文件每条记录首条的时间基准标注 */
        const val TIMEKEEPING = "+0$MARK$MARK"
    }
}
