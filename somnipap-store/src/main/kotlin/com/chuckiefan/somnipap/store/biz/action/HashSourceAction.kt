package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.summary.SessionSummary
import com.chuckiefan.somnipap.core.summary.SummaryMetric
import com.chuckiefan.somnipap.core.summary.TherapySettings
import com.chuckiefan.somnipap.store.biz.bo.SessionHashBo
import com.chuckiefan.somnipap.store.biz.factory.DomainFactory
import com.chuckiefan.somnipap.store.biz.param.HashInputParam
import com.chuckiefan.somnipap.store.biz.wrapper.CardFileWrapper
import java.security.MessageDigest
import java.util.TreeMap

/**
 * 单夜源内容指纹:逐文件 SHA-256 + STR 记录摘要,合成联合源哈希。
 * 指纹是增量导入的跳过依据:文件清单与哈希都不变、STR 记录摘要不变,则该夜跳过。
 */
class HashSourceAction {
    /** 计算该夜的文件哈希与联合源哈希 */
    fun hash(input: HashInputParam): SessionHashBo {
        val card = CardFileWrapper(input.cardRoot)
        val fileHashes = TreeMap<String, String>()
        input.files.forEach { file ->
            fileHashes[file.path] = sha256Hex(card.readBytes(file.path))
        }
        val digestLines =
            fileHashes.entries.map { (path, hash) -> "$path:$hash" } +
                listOf(strDigest(input.summary, input.settings))
        return SessionHashBo(fileHashes, sha256Hex(digestLines.joinToString("\n").toByteArray()))
    }

    /* STR 记录摘要:指标与设置的规范串(卡上该日记录内容变化时指纹随之变化) */
    private fun strDigest(summary: SessionSummary?, settings: TherapySettings?): String {
        val metricLines =
            if (summary == null) {
                emptyList()
            } else {
                SummaryMetric.entries.map { metric -> "$metric=${DomainFactory.metricValue(summary, metric)}" }
            }
        val settingLines =
            listOfNotNull(
                settings?.mode,
                settings?.minPressure,
                settings?.maxPressure,
                settings?.eprType,
                settings?.eprLevel,
            ).map { "$it" }
        return (metricLines + settingLines).joinToString("|")
    }

    /* SHA-256 十六进制 */
    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
