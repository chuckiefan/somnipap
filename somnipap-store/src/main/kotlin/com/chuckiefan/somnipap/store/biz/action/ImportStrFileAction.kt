package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.store.biz.domain.SourceFileDomain
import com.chuckiefan.somnipap.store.biz.exceptions.StoreException
import com.chuckiefan.somnipap.store.biz.param.ImportStrTargetParam
import com.chuckiefan.somnipap.store.biz.service.SourceFileService
import com.chuckiefan.somnipap.store.biz.wrapper.ArchiveWriterWrapper
import com.chuckiefan.somnipap.store.biz.wrapper.CardFileWrapper
import java.security.MessageDigest

/**
 * 全卡级 STR 汇总文件的登记与归档:STR.edf 每次导入重哈希,
 * 内容变化时重新归档并刷新登记行;该文件不参与单夜的源哈希。
 */
class ImportStrFileAction {
    /** 登记并归档 STR.edf,返回登记行主键 */
    fun import(target: ImportStrTargetParam): Long {
        val card = CardFileWrapper(target.cardRoot)
        val service = SourceFileService()
        requireOnCard(card)
        val facts = readFacts(card)
        val existing = service.findByPath(target.connection, target.deviceId, STR_PATH)
        if (existing != null && existing.contentHash == facts.hash) {
            return requireNotNull(existing.id) { "STR 登记行缺少主键" }
        }
        val archivePath = "${target.serial}/$STR_PATH"
        ArchiveWriterWrapper(target.cardRoot, target.archiveDir).copyWithCrc(STR_PATH, archivePath, facts.bytes)
        return upsertRow(target, existing, strDomain(target, existing?.id, facts))
    }

    /* 卡上必须有 STR.edf(全卡装配的前提) */
    private fun requireOnCard(card: CardFileWrapper) {
        if (!card.exists(STR_PATH)) {
            throw StoreException("卡上缺少 STR.edf,无法导入: 检查卡根目录")
        }
    }

    /* 文件内容事实:哈希与字节数(读一次共用) */
    private fun readFacts(card: CardFileWrapper): StrFacts {
        val content = card.readBytes(STR_PATH)
        return StrFacts(sha256Hex(content), content.size.toLong())
    }

    /* 登记行写入:已有行走更新,否则插入 */
    private fun upsertRow(target: ImportStrTargetParam, existing: SourceFileDomain?, domain: SourceFileDomain): Long {
        val service = SourceFileService()
        return if (existing != null) {
            service.update(target.connection, domain)
            requireNotNull(existing.id) { "STR 登记行缺少主键" }
        } else {
            service.insert(target.connection, domain)
        }
    }

    /* 登记行构造(全卡级:session 为空,无时间戳与记录数;归档路径由序列号派生) */
    private fun strDomain(target: ImportStrTargetParam, existingId: Long?, facts: StrFacts): SourceFileDomain = SourceFileDomain(
        id = existingId,
        deviceId = target.deviceId,
        sessionId = null,
        relativePath = STR_PATH,
        kind = FileKind.STR,
        contentHash = facts.hash,
        startedAt = null,
        recordCount = null,
        sampleRateHz = null,
        channels = null,
        crcPresent = CardFileWrapper(target.cardRoot).crcPresent(STR_PATH),
        archivePath = "${target.serial}/$STR_PATH",
        bytes = facts.bytes,
        importedAt = target.importedAt,
    )

    /* SHA-256 十六进制 */
    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    /* 内容事实小载体 */
    private data class StrFacts(val hash: String, val bytes: Long)

    private companion object {
        const val STR_PATH = "STR.edf"
    }
}
