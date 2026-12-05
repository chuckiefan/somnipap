package com.chuckiefan.somnipap.core.spi

import com.chuckiefan.somnipap.core.device.DeviceInfo
import java.nio.file.Path
import java.util.ServiceLoader

/** 已识别的设备:适配器与其设备标识 */
data class ResolvedAdapter(val adapter: DeviceAdapter, val device: DeviceInfo)

/** 设备适配器注册表:经 ServiceLoader 发现 classpath 上的实现 */
object DeviceAdapterRegistry {
    /** 加载全部已注册适配器 */
    fun loadAll(): List<DeviceAdapter> = ServiceLoader.load(DeviceAdapter::class.java).toList()

    /** 在卡根目录上识别设备:返回第一个检测命中的适配器及其设备标识;适配器读不出标识时其异常原样抛出 */
    fun resolve(cardRoot: Path): ResolvedAdapter? {
        loadAll().forEach { adapter ->
            val device = adapter.detect(cardRoot)
            if (device != null) {
                return ResolvedAdapter(adapter, device)
            }
        }
        return null
    }
}
