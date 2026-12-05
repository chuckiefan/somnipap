package com.chuckiefan.somnipap.resmed.biz.action

import com.chuckiefan.somnipap.core.event.RespiratoryEvent
import com.chuckiefan.somnipap.core.inventory.UnknownLabel
import com.chuckiefan.somnipap.core.inventory.UnknownLabelKind
import com.chuckiefan.somnipap.resmed.biz.bo.EventResultBo
import com.chuckiefan.somnipap.resmed.biz.label.SignalLabelCatalog
import com.chuckiefan.somnipap.resmed.biz.param.ParseInputParam

/**
 * 标注文件(EVE/CSL)解析:标注文本按目录映射为事件类型;
 * 未收录文本全部报告。时刻为绝对时刻(文件起点加标注相对起点)。
 */
class ParseAnnotationAction {
    fun parse(input: ParseInputParam): EventResultBo {
        val reader = input.reader
        val events = ArrayList<RespiratoryEvent>()
        val unknownLabels = ArrayList<UnknownLabel>()
        reader.annotations.forEach { annotation ->
            val type = SignalLabelCatalog.eventType(annotation.text)
            if (type == null) {
                unknownLabels += UnknownLabel(input.relativePath, UnknownLabelKind.EVENT, null, annotation.text)
            } else {
                events +=
                    RespiratoryEvent(
                        type = type,
                        occurredAt = input.startedAt.plusSeconds(annotation.onsetSeconds.toLong()),
                        durationSeconds = annotation.durationSeconds,
                    )
            }
        }
        return EventResultBo(events, unknownLabels)
    }
}
