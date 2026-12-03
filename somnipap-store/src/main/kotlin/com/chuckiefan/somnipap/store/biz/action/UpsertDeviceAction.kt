package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.store.biz.bo.DeviceIdentityBo
import com.chuckiefan.somnipap.store.biz.domain.DeviceDomain
import com.chuckiefan.somnipap.store.biz.service.DeviceService
import java.sql.Connection
import java.time.LocalDateTime

/** 设备建档:manager 编排导入时经此 action 取设备主键 */
class UpsertDeviceAction {
    /** 取设备;不存在时以导入时刻建档 */
    fun upsert(conn: Connection, identity: DeviceIdentityBo, at: LocalDateTime): DeviceDomain = DeviceService().upsert(conn, identity, at)

    /** 刷新最近导入时刻 */
    fun touch(conn: Connection, deviceId: Long, at: LocalDateTime) {
        DeviceService().touch(conn, deviceId, at)
    }
}
