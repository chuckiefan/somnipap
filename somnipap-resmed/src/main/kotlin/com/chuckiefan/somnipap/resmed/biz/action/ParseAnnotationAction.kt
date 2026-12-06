package com.chuckiefan.somnipap.resmed.biz.action

import com.chuckiefan.somnipap.core.event.RespiratoryEvent
import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.edf.api.model.EdfAnnotation
import com.chuckiefan.somnipap.resmed.biz.bo.EventResultBo
import com.chuckiefan.somnipap.resmed.biz.label.S10LabelCatalog
import com.chuckiefan.somnipap.resmed.biz.param.ParseInputParam
import kotlin.math.floor

/**
 * 标注文件(EVE/CSL)解析:标注文本按 [S10LabelCatalog] 映射为事件类型,
 * 时刻以文件头起始时刻加标注相对起点为绝对时刻,时长不大于 0 视为无时长;
 * 每个标注文件开头的时间基准标注(Recording starts)不是事件,未收录文本全部报告。
 */
class ParseAnnotationAction {
    fun parse(input: ParseInputParam): EventResultBo {
        val body = input.reader.annotations.filterNot { it.text == S10LabelCatalog.RECORDING_STARTS }
        return EventResultBo(eventsOf(input, body), unknownOf(input, body))
    }

    /* 标注正文的呼吸事件(未收录文本不产生事件) */
    private fun eventsOf(input: ParseInputParam, body: List<EdfAnnotation>): List<RespiratoryEvent> =
        body.mapNotNull { annotation -> eventOf(input, annotation) }

    /* 单条标注的事件;未收录文本返回 null */
    private fun eventOf(input: ParseInputParam, annotation: EdfAnnotation): RespiratoryEvent? {
        val type = S10LabelCatalog.eventType(annotation.text) ?: return null
        return RespiratoryEvent(
            type = type,
            occurredAt = input.startedAt.plusSeconds(floor(annotation.onsetSeconds).toLong()),
            durationSeconds = annotation.durationSeconds?.takeIf { it > 0 },
            sourcePath = input.relativePath,
        )
    }

    /* 未收录的标注文本 */
    private fun unknownOf(input: ParseInputParam, body: List<EdfAnnotation>): List<UnknownLabel> =
        body.filter { S10LabelCatalog.eventType(it.text) == null }
            .map { UnknownLabel(input.relativePath, UnknownLabelKind.EVENT, null, it.text) }
}
