package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.store.biz.domain.DeviceDomain
import com.chuckiefan.somnipap.store.biz.service.DeviceService
import java.sql.Connection

/** 最新设备查询:多设备库取最近导入的设备,空库返回 null */
class LatestDeviceAction {
    /** 最近一次导入的设备 */
    fun latest(conn: Connection): DeviceDomain? = DeviceService().findLatest(conn)
}
