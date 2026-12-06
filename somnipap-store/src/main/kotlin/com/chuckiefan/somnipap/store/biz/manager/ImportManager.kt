package com.chuckiefan.somnipap.store.biz.manager

import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.ParsedFile
import com.chuckiefan.somnipap.core.inventory.SessionInventory
import com.chuckiefan.somnipap.store.biz.action.AggregateMinuteAction
import com.chuckiefan.somnipap.store.biz.action.HashSourceAction
import com.chuckiefan.somnipap.store.biz.action.ImportSessionAction
import com.chuckiefan.somnipap.store.biz.action.ImportStrFileAction
import com.chuckiefan.somnipap.store.biz.action.UpsertDeviceAction
import com.chuckiefan.somnipap.store.biz.bo.DeviceIdentityBo
import com.chuckiefan.somnipap.store.biz.bo.ImportAction
import com.chuckiefan.somnipap.store.biz.bo.ImportReportBo
import com.chuckiefan.somnipap.store.biz.bo.SessionOutcomeBo
import com.chuckiefan.somnipap.store.biz.domain.DeviceDomain
import com.chuckiefan.somnipap.store.biz.exceptions.StoreException
import com.chuckiefan.somnipap.store.biz.param.HashInputParam
import com.chuckiefan.somnipap.store.biz.param.ImportParam
import com.chuckiefan.somnipap.store.biz.param.ImportSessionTargetParam
import com.chuckiefan.somnipap.store.biz.param.ImportStrTargetParam
import com.chuckiefan.somnipap.store.biz.wrapper.ArchiveWriterWrapper
import com.chuckiefan.somnipap.store.biz.wrapper.DatabaseWrapper
import java.nio.file.InvalidPathException
import java.nio.file.Path
import java.nio.file.Paths
import java.sql.Connection
import java.time.LocalDateTime
import java.time.OffsetDateTime

/**
 * 全卡导入编排:归档目录就绪、设备建档、STR 登记归档、逐夜幂等导入,单事务提交。
 * 任一夜失败整体回滚,库保持导入前状态。
 */
class ImportManager(private val database: DatabaseWrapper) {
    private val deviceAction = UpsertDeviceAction()
    private val strAction = ImportStrFileAction()
    private val hashAction = HashSourceAction()
    private val sessionAction = ImportSessionAction()
    private val minuteAction = AggregateMinuteAction()

    /** 导入全卡清单,返回逐夜结果报告 */
    fun import(request: ImportParam): ImportReportBo {
        archive(request).createRoot()
        val conn = database.open()
        try {
            val report = importAll(ImportRun(conn, request, LocalDateTime.now()))
            conn.commit()
            return report
        } catch (e: Exception) {
            conn.rollback()
            throw translated(e)
        } finally {
            conn.close()
        }
    }

    /* 事务主体:入口消毒 → 设备建档 → STR 登记归档 → 逐夜导入 → 分钟聚合重建 → 刷新最近导入时刻 */
    private fun importAll(run: ImportRun): ImportReportBo {
        val inventory = sanitize(run.request.inventory)
        val device = deviceAction.upsert(run.conn, identityOf(inventory), run.at)
        strAction.import(strTarget(run, device.id, device.serial))
        val outcomes = inventory.sessions.map { session -> importSession(run, device, session) }
        rebuildMinutes(run, outcomes)
        deviceAction.touch(run.conn, device.id, run.at)
        return ImportReportBo(device.serial, outcomes.sortedBy { it.sessionDate }, run.at)
    }

    /* 分钟聚合整夜重建:实际写入的夜(跳过的夜数据未动,不重建),以及文件搬出后的原归属夜 */
    private fun rebuildMinutes(run: ImportRun, outcomes: List<SessionOutcomeBo>) {
        val sessionIds =
            outcomes
                .filter { it.action != ImportAction.SKIPPED }
                .flatMap { it.movedFromSessions + it.sessionId }
                .distinct()
        sessionIds.forEach { sessionId -> minuteAction.rebuild(run.conn, sessionId) }
    }

    /* 入口消毒:序列号白名单校验;文件、标签来源与趋势/事件的来源路径规范化,阻断路径逃逸、空路径与等价路径多键;
     * 趋势与事件的来源路径不再有空白豁免——空白原样保留,由该夜的来源校验按清单外路径拒绝 */
    private fun sanitize(inventory: CardInventory): CardInventory {
        validateSerial(inventory.device.serialNumber)
        return inventory.copy(
            sessions =
            inventory.sessions.map { session ->
                sanitizedSession(session)
            },
        )
    }

    /* 单夜消毒:文件路径、标签来源路径与趋势/事件的来源路径 */
    private fun sanitizedSession(session: SessionInventory): SessionInventory = session.copy(
        files = rejectDuplicatePaths(session.files.map { it.copy(path = normalizePath(it.path)) }),
        unknownLabels = session.unknownLabels.map { it.copy(sourceFile = normalizePath(it.sourceFile)) },
        trends = session.trends.map { it.copy(sourcePath = normalizeAttribution(it.sourcePath)) },
        events = session.events.map { it.copy(sourcePath = normalizeAttribution(it.sourcePath)) },
    )

    /* 序列号只允许字母数字与有限符号(会进入归档目录名) */
    private fun validateSerial(serial: String) {
        if (!SERIAL_PATTERN.matches(serial)) {
            throw StoreException("序列号含非法字符,拒绝导入: $serial")
        }
    }

    /* 等价路径检查:规范化后同一路径出现两次说明清单自相矛盾,入口处明确拒绝,不留给唯一键冲突回滚时只报一条 SQL 错误 */
    private fun rejectDuplicatePaths(files: List<ParsedFile>): List<ParsedFile> {
        val duplicated = files.groupBy { it.path }.filterValues { it.size > 1 }.keys
        if (duplicated.isNotEmpty()) {
            throw StoreException("清单内同一路径出现多次,拒绝导入: ${duplicated.joinToString()}")
        }
        return files
    }

    /* 相对路径规范化:拒绝绝对路径、空路径与越出根目录的 .. 段 */
    private fun normalizePath(raw: String): String {
        val path =
            try {
                Paths.get(raw)
            } catch (e: InvalidPathException) {
                throw StoreException("文件路径非法: $raw", e)
            }
        val normalized = path.normalize()
        val rejection =
            when {
                raw.isBlank() -> "文件相对路径为空"
                path.isAbsolute -> "文件相对路径是绝对路径"
                normalized.startsWith(Path.of("..")) -> "文件相对路径越出卡根目录"
                normalized.toString().isEmpty() -> "文件相对路径化简后为空"
                else -> null
            }
        if (rejection != null) {
            throw StoreException("$rejection,拒绝导入: $raw")
        }
        return normalized.toString()
    }

    /* 来源路径规范化:非空时与文件路径做同样的规范化;空白不再被放行进库,该夜的来源校验会拒绝 */
    private fun normalizeAttribution(raw: String): String = if (raw.isBlank()) raw else normalizePath(raw)

    /* 单夜:计算源指纹后交给导入 action(跳过与合并由 action 判定) */
    private fun importSession(run: ImportRun, device: DeviceDomain, session: SessionInventory): SessionOutcomeBo {
        val files = session.files.filter { it.kind != FileKind.STR }
        val hash = hashAction.hash(HashInputParam(run.request.cardRoot, files, session.summary, session.settings))
        val target =
            ImportSessionTargetParam(
                connection = run.conn,
                deviceId = device.id,
                serial = device.serial,
                sessionInventory = session,
                fileHashes = hash.fileHashes,
                sourceHash = hash.sourceHash,
                cardRoot = run.request.cardRoot,
                archiveDir = run.request.archiveDir,
                utcOffset = OffsetDateTime.now().offset.toString(),
                importedAt = run.at,
                force = run.request.force,
                sampleLoader = run.request.sampleLoader,
            )
        return sessionAction.import(target)
    }

    /* 设备标识载荷 */
    private fun identityOf(inventory: CardInventory): DeviceIdentityBo = DeviceIdentityBo(
        serial = inventory.device.serialNumber,
        brand = inventory.device.brand,
        model = inventory.device.model,
        firmware = inventory.device.firmware,
    )

    /* STR 登记入参 */
    private fun strTarget(run: ImportRun, deviceId: Long, serial: String): ImportStrTargetParam = ImportStrTargetParam(
        connection = run.conn,
        deviceId = deviceId,
        cardRoot = run.request.cardRoot,
        archiveDir = run.request.archiveDir,
        serial = serial,
        importedAt = run.at,
    )

    /* 异常翻译:StoreException 原样抛出,其余包进 StoreException */
    private fun translated(e: Exception): StoreException = if (e is StoreException) e else StoreException("导入失败,已回滚: ${e.message}", e)

    /* 归档写入封装(目录创建与复制的实现所在) */
    private fun archive(request: ImportParam) = ArchiveWriterWrapper(request.cardRoot, request.archiveDir)

    private companion object {
        /* 序列号白名单:进入归档目录名的值必须完全匹配 */
        val SERIAL_PATTERN = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,62}")
    }

    /* 一次导入运行的过程数据 */
    private data class ImportRun(val conn: Connection, val request: ImportParam, val at: LocalDateTime)
}
