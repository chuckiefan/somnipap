package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.query.DeviceOverview
import com.chuckiefan.somnipap.store.biz.service.DeviceService
import com.chuckiefan.somnipap.store.biz.service.SessionService
import java.sql.Connection

/** 设备概况查询 */
class DeviceOverviewAction {
    /** 取设备概况;库中无设备时返回 null */
    fun overview(conn: Connection): DeviceOverview? {
        val device = DeviceService().findLatest(conn) ?: return null
        val stats = SessionService().stats(conn, device.id)
        return DeviceOverview(
            serialNumber = device.serial,
            brand = device.brand,
            model = device.model,
            firmware = device.firmware,
            firstSessionDate = stats.firstDate,
            lastSessionDate = stats.lastDate,
            sessionCount = stats.sessionCount.toInt(),
            lastImportAt = device.lastImportAt,
        )
    }
}
