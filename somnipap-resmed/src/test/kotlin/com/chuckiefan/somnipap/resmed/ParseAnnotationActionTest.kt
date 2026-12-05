package com.chuckiefan.somnipap.resmed

import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.edf.api.sdk.EdfFileReader
import com.chuckiefan.somnipap.resmed.biz.action.ParseAnnotationAction
import com.chuckiefan.somnipap.resmed.biz.bo.EventResultBo
import com.chuckiefan.somnipap.resmed.biz.param.ParseInputParam
import com.chuckiefan.somnipap.resmed.testing.S10SyntheticCard
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDateTime

/** 标注文件(EVE/CSL)解析:事件类型、时刻基准与未识别文本 */
class ParseAnnotationActionTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `EVE 标注解析为事件且以文件头起始时刻为基准`() {
        val card = tempDir.resolve("card")
        /* 头部起始时刻比文件名时间戳晚 7 秒,事件时刻应跟着偏移 */
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(headerOffsetSeconds = HEADER_OFFSET_SECONDS))
        val headerStart = FIRST_SEGMENT_START.plusSeconds(HEADER_OFFSET_SECONDS.toLong())

        val result = parse(card, FIRST_EVE_PATH, headerStart)

        assertThat(result.unknownLabels).isEmpty()
        assertThat(result.events).hasSize(EVE_EVENTS)
        val obstructive = result.events[0]
        assertThat(obstructive.type).isEqualTo(RespiratoryEventType.OBSTRUCTIVE_APNEA)
        assertThat(obstructive.occurredAt).isEqualTo(headerStart.plusSeconds(OBSTRUCTIVE_ONSET))
        assertThat(obstructive.durationSeconds).isEqualTo(OBSTRUCTIVE_DURATION)
        val hypopnea = result.events[1]
        assertThat(hypopnea.type).isEqualTo(RespiratoryEventType.HYPOPNEA)
        assertThat(hypopnea.occurredAt).isEqualTo(headerStart.plusSeconds(HYPOPNEA_ONSET))
        /* 夹具的 Hypopnea 时长写 0,按无时长处理 */
        assertThat(hypopnea.durationSeconds).isNull()
        val unclassified = result.events[2]
        assertThat(unclassified.type).isEqualTo(RespiratoryEventType.UNCLASSIFIED_APNEA)
        assertThat(unclassified.occurredAt).isEqualTo(headerStart.plusSeconds(UNCLASSIFIED_ONSET))
        assertThat(unclassified.durationSeconds).isEqualTo(UNCLASSIFIED_DURATION)
        result.events.forEach { event -> assertThat(event.sourcePath).isEqualTo(FIRST_EVE_PATH) }
    }

    @Test
    fun `Recording starts 不是事件`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options())

        val result = parse(card, FIRST_EVE_PATH, FIRST_SEGMENT_START)

        assertThat(result.unknownLabels).isEmpty()
        /* 时间基准标注落在起点 0 秒,不应有事件挂在文件起点上 */
        assertThat(result.events.map { it.occurredAt }).doesNotContain(FIRST_SEGMENT_START)
    }

    @Test
    fun `CSL 标注解析为事件`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options())

        val result = parse(card, FIRST_CSL_PATH, FIRST_SEGMENT_START)

        assertThat(result.unknownLabels).isEmpty()
        assertThat(result.events).hasSize(1)
        assertThat(result.events[0].type).isEqualTo(RespiratoryEventType.CENTRAL_APNEA)
        assertThat(result.events[0].occurredAt).isEqualTo(FIRST_SEGMENT_START.plusSeconds(CENTRAL_ONSET))
        assertThat(result.events[0].durationSeconds).isEqualTo(CENTRAL_DURATION)
        assertThat(result.events[0].sourcePath).isEqualTo(FIRST_CSL_PATH)
    }

    @Test
    fun `未收录的事件文本进入未识别清单`() {
        val card = tempDir.resolve("card")
        S10SyntheticCard.writeCard(card, S10SyntheticCard.Options(unknownEventText = "Snore"))

        val result = parse(card, FIRST_EVE_PATH, FIRST_SEGMENT_START)

        assertThat(result.unknownLabels).hasSize(1)
        val unknown = result.unknownLabels[0]
        assertThat(unknown.kind).isEqualTo(UnknownLabelKind.EVENT)
        assertThat(unknown.signalIndex).isNull()
        assertThat(unknown.label).isEqualTo("Snore")
        assertThat(result.events).hasSize(EVE_EVENTS)
    }

    /* 用读取门面构造解析入参:起点取文件头起始时刻,与装配层一致 */
    private fun parse(card: Path, relativePath: String, startedAt: LocalDateTime): EventResultBo =
        EdfFileReader.open(card.resolve(relativePath)).use { reader ->
            ParseAnnotationAction().parse(ParseInputParam(reader, relativePath, startedAt, FileKind.EVE))
        }

    private companion object {
        const val FIRST_EVE_PATH = "DATALOG/20261130/20261130_213005_EVE.edf"
        const val FIRST_CSL_PATH = "DATALOG/20261130/20261130_213005_CSL.edf"

        val FIRST_SEGMENT_START = S10SyntheticCard.sessionDateOf(0).atTime(21, 30, 5)

        /* 头部起始时刻比文件名时间戳晚的秒数 */
        const val HEADER_OFFSET_SECONDS = 7

        /* 第一段 EVE 的 3 个事件:阻塞型、低通气、未分类 */
        const val EVE_EVENTS = 3

        /* EVE 标注的相对起点与时长(秒),与夹具的标注公式一致 */
        const val OBSTRUCTIVE_ONSET = 3600L
        const val OBSTRUCTIVE_DURATION = 15.0
        const val HYPOPNEA_ONSET = 7200L
        const val UNCLASSIFIED_ONSET = 9000L
        const val UNCLASSIFIED_DURATION = 8.0

        /* CSL 标注的相对起点与时长(秒) */
        const val CENTRAL_ONSET = 5400L
        const val CENTRAL_DURATION = 12.0
    }
}
