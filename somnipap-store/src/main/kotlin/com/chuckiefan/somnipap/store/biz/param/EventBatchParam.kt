package com.chuckiefan.somnipap.store.biz.param

import com.chuckiefan.somnipap.store.biz.domain.EventDomain

/** 单个标注文件的事件批量写入载荷 */
data class EventBatchParam(val sessionId: Long, val fileId: Long, val rows: List<EventDomain>)
