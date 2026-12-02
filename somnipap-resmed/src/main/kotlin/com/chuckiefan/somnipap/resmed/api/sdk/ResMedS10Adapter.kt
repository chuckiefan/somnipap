package com.chuckiefan.somnipap.resmed.api.sdk

import com.chuckiefan.somnipap.core.device.DeviceInfo
import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.spi.DeviceAdapter
import com.chuckiefan.somnipap.resmed.biz.manager.CardInventoryManager
import java.nio.file.Path

/**
 * 瑞思迈 S10(AirSense 10 / AirCurve 10)SD 卡适配器:实现 core 的设备适配器
 * SPI,经 ServiceLoader 对上层暴露。清洁室实现约束见 CONTRIBUTING.md。
 */
class ResMedS10Adapter : DeviceAdapter {
    override val brand: String = "ResMed"

    private val manager = CardInventoryManager()

    override fun detect(cardRoot: Path): DeviceInfo? = manager.detectDevice(cardRoot)

    override fun readCardInventory(cardRoot: Path): CardInventory {
        val device =
            manager.detectDevice(cardRoot)
                ?: error("未检测到 ResMed S10 设备:${cardRoot.toAbsolutePath()}")
        return manager.buildInventory(cardRoot, device)
    }
}
