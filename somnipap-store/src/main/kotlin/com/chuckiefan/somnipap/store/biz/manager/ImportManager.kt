package com.chuckiefan.somnipap.store.biz.manager

import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.SessionInventory
import com.chuckiefan.somnipap.store.biz.action.HashSourceAction
import com.chuckiefan.somnipap.store.biz.action.ImportSessionAction
import com.chuckiefan.somnipap.store.biz.action.ImportStrFileAction
import com.chuckiefan.somnipap.store.biz.action.UpsertDeviceAction
import com.chuckiefan.somnipap.store.biz.bo.DeviceIdentityBo
import com.chuckiefan.somnipap.store.biz.bo.ImportReportBo
import com.chuckiefan.somnipap.store.biz.bo.SessionOutcomeBo
import com.chuckiefan.somnipap.store.biz.domain.DeviceDomain
import com.chuckiefan.somnipap.store.biz.exceptions.StoreException
import com.chuckiefan.somnipap.store.biz.param.HashInputParam
import com.chuckiefan.somnipap.store.biz.param.ImportParam
import com.chuckiefan.somnipap.store.biz.param.ImportSessionTargetParam
import com.chuckiefan.somnipap.store.biz.param.ImportStrTargetParam
import com.chuckiefan.somnipap.store.biz.wrapper.DatabaseWrapper
import java.sql.Connection
import java.time.LocalDateTime
import java.time.OffsetDateTime

/**
 * 全卡导入编排:设备建档、STR 登记归档、逐夜幂等导入,单事务提交。
 * 任一夜失败整体回滚,库保持导入前状态。
 */
class ImportManager(private val database: DatabaseWrapper) {
    private val deviceAction = UpsertDeviceAction()
    private val strAction = ImportStrFileAction()
    private val hashAction = HashSourceAction()
    private val sessionAction = ImportSessionAction()

    /** 导入全卡清单,返回逐夜结果报告 */
    fun import(param: ImportParam): ImportReportBo {
        val conn = database.open()
        try {
            val report = importAll(ImportRun(conn, param, LocalDateTime.now()))
            conn.commit()
            return report
        } catch (e: Exception) {
            conn.rollback()
            throw translated(e)
        } finally {
            conn.close()
        }
    }

    /* 事务主体:设备建档 → STR 登记归档 → 逐夜导入 → 刷新最近导入时刻 */
    private fun importAll(run: ImportRun): ImportReportBo {
        val inventory = run.param.inventory
        val device = deviceAction.upsert(run.conn, identityOf(inventory), run.at)
        strAction.import(strTarget(run, device.id, device.serial))
        val outcomes = inventory.sessions.map { session -> importSession(run, device, session) }
        deviceAction.touch(run.conn, device.id, run.at)
        return ImportReportBo(device.serial, outcomes.sortedBy { it.sessionDate }, run.at)
    }

    /* 单夜:计算源指纹后交给导入 action(跳过与合并由 action 判定) */
    private fun importSession(run: ImportRun, device: DeviceDomain, session: SessionInventory): SessionOutcomeBo {
        val files = session.files.filter { it.kind != FileKind.STR }
        val hash = hashAction.hash(HashInputParam(run.param.cardRoot, files, session.summary, session.settings))
        val target =
            ImportSessionTargetParam(
                connection = run.conn,
                deviceId = device.id,
                serial = device.serial,
                sessionInventory = session,
                fileHashes = hash.fileHashes,
                sourceHash = hash.sourceHash,
                cardRoot = run.param.cardRoot,
                archiveDir = run.param.archiveDir,
                utcOffset = OffsetDateTime.now().offset.toString(),
                importedAt = run.at,
                force = run.param.force,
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
        cardRoot = run.param.cardRoot,
        archiveDir = run.param.archiveDir,
        serial = serial,
        importedAt = run.at,
    )

    /* 异常翻译:StoreException 原样抛出,其余包进 StoreException */
    private fun translated(e: Exception): StoreException = if (e is StoreException) e else StoreException("导入失败,已回滚: ${e.message}", e)

    /* 一次导入运行的过程数据 */
    private data class ImportRun(val conn: Connection, val param: ImportParam, val at: LocalDateTime)
}
