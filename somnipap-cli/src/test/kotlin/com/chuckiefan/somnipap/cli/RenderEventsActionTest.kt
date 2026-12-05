package com.chuckiefan.somnipap.cli

import com.chuckiefan.somnipap.cli.biz.action.RenderEventsAction
import com.chuckiefan.somnipap.core.event.RespiratoryEventType
import com.chuckiefan.somnipap.core.query.EventPage
import com.chuckiefan.somnipap.core.query.EventRecord
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** 事件列表渲染:每种事件类型都渲染出对应的中文名 */
class RenderEventsActionTest {
    @Test
    fun `各事件类型都有中文名`() {
        RespiratoryEventType.entries.forEach { type ->
            val page = EventPage(
                LocalDate.of(2026, 11, 30),
                1,
                false,
                listOf(EventRecord(LocalDateTime.of(2026, 11, 30, 23, 0, 0), type, 10.0)),
            )

            val lines = RenderEventsAction().render(page)

            assertThat(lines[1]).contains(labelOf(type))
        }
    }

    /* 各事件类型的期望中文名 */
    private fun labelOf(type: RespiratoryEventType): String = when (type) {
        RespiratoryEventType.OBSTRUCTIVE_APNEA -> "阻塞型呼吸暂停"
        RespiratoryEventType.CENTRAL_APNEA -> "中枢型呼吸暂停"
        RespiratoryEventType.HYPOPNEA -> "低通气"
        RespiratoryEventType.CHEYNE_STOKES -> "陈-施呼吸周期"
        RespiratoryEventType.UNCLASSIFIED_APNEA -> "未分类呼吸暂停"
    }
}
