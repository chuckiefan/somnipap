package com.chuckiefan.somnipap.store.biz.service

import com.chuckiefan.somnipap.store.biz.bo.DeviceIdentityBo
import com.chuckiefan.somnipap.store.biz.domain.DeviceDomain
import com.chuckiefan.somnipap.store.biz.mapper.DeviceMapper
import java.sql.Connection
import java.time.LocalDateTime

/** device 表服务:单表读写,只被 action 调用 */
class DeviceService {
    private val mapper = DeviceMapper()

    /** 按序列号取设备;不存在时以给定时刻建档 */
    fun upsert(conn: Connection, identity: DeviceIdentityBo, at: LocalDateTime): DeviceDomain {
        val existing = mapper.findBySerial(conn, identity.serial)
        if (existing != null) {
            return existing
        }
        val id = mapper.insert(conn, insertOf(identity, at))
        return requireNotNull(mapper.findById(conn, id)) { "设备建档后读取失败: $id" }
    }

    /** 最近导入的设备(唯一设备场景;多设备时取最近导入) */
    fun findLatest(conn: Connection): DeviceDomain? = mapper.findLatest(conn)

    /** 刷新最近导入时刻 */
    fun touch(conn: Connection, deviceId: Long, at: LocalDateTime) {
        mapper.updateLastImport(conn, deviceId, at)
    }

    /* 新设备建档 */
    private fun insertOf(identity: DeviceIdentityBo, at: LocalDateTime): DeviceDomain = DeviceDomain(
        id = 0L,
        serial = identity.serial,
        brand = identity.brand,
        model = identity.model,
        firmware = identity.firmware,
        firstSeenAt = at,
        lastImportAt = null,
    )
}
